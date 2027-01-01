package dev.hyperspacewormholes.wormholes.boss;

import com.cobblemon.mod.common.api.battles.model.PokemonBattle;
import com.cobblemon.mod.common.api.battles.model.actor.BattleActor;
import com.cobblemon.mod.common.api.pokemon.PokemonProperties;
import com.cobblemon.mod.common.battles.*;
import com.cobblemon.mod.common.battles.pokemon.BattlePokemon;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.cobblemon.mod.common.net.messages.client.battle.BattleHealthChangePacket;
import com.cobblemon.mod.common.pokemon.Pokemon;
import dev.hyperspacewormholes.wormholes.Wormholes;
import dev.hyperspacewormholes.wormholes.network.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.fabricmc.fabric.api.networking.v1.*;
import net.minecraft.Util;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

public final class Bosses {
    private static final Map<UUID, Boss> BOSSES = new LinkedHashMap<>();
    private static final Map<Pokemon, Boss> BOSS_POKEMON = Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<UUID, Entity> LINKED_ENTITIES = new ConcurrentHashMap<>();
    private static final Map<PokemonBattle, Boss> BOSS_BATTLES = new IdentityHashMap<>();
    private static final Map<String, String> TYPE_BOOSTERS = Map.ofEntries(
            Map.entry("normal", "silk_scarf"), Map.entry("fire", "charcoal_stick"), Map.entry("water", "mystic_water"),
            Map.entry("grass", "miracle_seed"), Map.entry("electric", "magnet"), Map.entry("ice", "never_melt_ice"),
            Map.entry("fighting", "black_belt"), Map.entry("poison", "poison_barb"), Map.entry("ground", "soft_sand"),
            Map.entry("flying", "sharp_beak"), Map.entry("psychic", "twisted_spoon"), Map.entry("bug", "silver_powder"),
            Map.entry("rock", "hard_stone"), Map.entry("ghost", "spell_tag"), Map.entry("dragon", "dragon_fang"),
            Map.entry("dark", "black_glasses"), Map.entry("steel", "metal_coat"), Map.entry("fairy", "fairy_feather"));
    private static boolean isSendingOwnUpdate;
    // This runs for every Pokemon's max HP and most of the time there aren't any bosses
    private static volatile int trackedCount;

    public static void register() {
        BossConfig.load();
        BossDefs.register();
        ShowdownPool.loadScript();
        registerPackets();
        registerEvents();
        BossCatching.register();
    }

    private static void registerPackets() {
        PayloadTypeRegistry.playS2C().register(BossLinkPayload.TYPE, BossLinkPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(BossCameraPayload.TYPE, BossCameraPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(BossCameraCopyPayload.TYPE, BossCameraCopyPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(BossWaitPayload.TYPE, BossWaitPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(BossSlotsPayload.TYPE, BossSlotsPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(BossBanPayload.TYPE, BossBanPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(BossSeenPayload.TYPE, BossSeenPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(BossSeenPayload.TYPE, (payload, context) -> onSeen(context.player()));
    }

    private static void registerEvents() {
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            for (Boss boss : BOSSES.values()) sendCamera(boss, List.of(handler.getPlayer()));
            LINKED_ENTITIES.forEach((pokemon, entity) ->
                    Boss.sendPacket(handler.getPlayer(), new BossLinkPayload(pokemon, entity.getId())));
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> tick());
        ServerEntityEvents.ENTITY_LOAD.register(Bosses::onLoad);
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            getAll().forEach(Boss::close);
            BOSSES.clear();
            BossCatching.clear();
            BOSS_BATTLES.clear();
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            LINKED_ENTITIES.clear();
            BOSS_POKEMON.clear();
            trackedCount = 0;
        });
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> BossCommand.register(dispatcher));
    }

    public static @Nullable Boss get(@Nullable Entity entity) {
        if (entity == null || entity.level().isClientSide()) return null;
        return BOSSES.get(entity.getUUID());
    }

    public static @Nullable Boss get(Pokemon pokemon) {
        if (trackedCount == 0) return null;
        return BOSS_POKEMON.get(pokemon);
    }

    public static List<Boss> getAll() {
        return List.copyOf(BOSSES.values());
    }

    public static @Nullable Entity getTarget(Entity entity) {
        Boss boss = get(entity);
        return boss == null ? null : boss.getCurrentTarget();
    }

    public static List<BattlePokemon> getSentOut(BattleActor actor) {
        return actor.getActivePokemon().stream().map(ActiveBattlePokemon::getBattlePokemon)
                .filter(pokemon -> pokemon != null && pokemon.getEntity() != null && !pokemon.getEntity().isRemoved()).toList();
    }

    public static List<PokemonEntity> getSentOut(ServerPlayer player) {
        PokemonBattle battle = BattleRegistry.getBattleByParticipatingPlayer(player);
        if (battle == null) return List.of();
        return getSentOut(battle.getActor(player)).stream().map(BattlePokemon::getEntity).toList();
    }

    static void trackPokemon(Pokemon pokemon, Boss boss) {
        BOSS_POKEMON.put(pokemon, boss);
        trackedCount = BOSS_POKEMON.size();
    }

    static void forgetPokemon(Pokemon pokemon) {
        BOSS_POKEMON.remove(pokemon);
        trackedCount = BOSS_POKEMON.size();
        Entity linked = LINKED_ENTITIES.remove(pokemon.getUuid());
        if (linked != null) sendLink(pokemon, linked, -1);
    }

    static void linkCopy(Pokemon copy, Entity entity) {
        LINKED_ENTITIES.put(copy.getUuid(), entity);
        Boss boss = get(entity);
        if (boss != null) sendCamera(boss);
        sendLink(copy, entity, entity.getId());
    }

    private static void sendLink(Pokemon copy, Entity entity, int id) {
        BossLinkPayload payload = new BossLinkPayload(copy.getUuid(), id);
        for (ServerPlayer player : entity.getServer().getPlayerList().getPlayers()) Boss.sendPacket(player, payload);
    }

    static void sendCamera(Boss boss) {
        sendCamera(boss, boss.entity.getServer().getPlayerList().getPlayers());
    }

    private static void sendCamera(Boss boss, List<ServerPlayer> players) {
        BossCamera camera = boss.getCamera();
        if (camera == null) return;
        BossCameraPayload payload = new BossCameraPayload(boss.entity.getId(), camera);
        for (ServerPlayer player : players) Boss.sendPacket(player, payload);
    }

    static void trackBattle(PokemonBattle battle, Boss boss) {
        BOSS_BATTLES.put(battle, boss);
    }

    static void untrackBattle(@Nullable PokemonBattle battle) {
        BOSS_BATTLES.remove(battle);
    }

    // The boss's own updates would come back in through onHealthChange or shareLine
    static void sendOwnUpdate(Runnable action) {
        isSendingOwnUpdate = true;
        try {
            action.run();
        } finally {
            isSendingOwnUpdate = false;
        }
    }

    public static void onHealthChange(PokemonBattle battle, BattleActor source, Object allyPacket, Object opponentPacket) {
        if (isSendingOwnUpdate || !(allyPacket instanceof BattleHealthChangePacket ally) || !BOSS_BATTLES.containsKey(battle)) return;
        BOSS_BATTLES.get(battle).hud.onHealthShown(source, ally, opponentPacket);
    }

    public static void shareLine(PokemonBattle battle, Component message) {
        if (isSendingOwnUpdate || battle.getTurn() < 1 || !BOSS_BATTLES.containsKey(battle)) return;
        boolean isTurnLine = message.getContents() instanceof TranslatableContents line && line.getKey().equals("cobblemon.battle.turn");
        if (!isTurnLine) BOSS_BATTLES.get(battle).chat.addLine(battle, message);
    }

    public static boolean isHoldingMenus(PokemonBattle battle) {
        Boss boss = BOSS_BATTLES.get(battle);
        return boss != null && boss.gate.isClosed();
    }

    public static boolean holdTurn(BattleActor actor) {
        if (!isHoldingMenus(actor.getBattle())) return false;
        for (BossTrainer trainer : BOSS_BATTLES.get(actor.getBattle()).trainers) {
            if (trainer.battle == actor.getBattle()) return trainer.turnHeld = true;
        }
        return false;
    }

    private static void onSeen(ServerPlayer player) {
        for (Boss boss : BOSSES.values()) {
            BossTrainer trainer = boss.findTrainer(player.getUUID());
            if (trainer != null) trainer.isWatching = false;
        }
    }

    public static @Nullable Vec3 getSendOutPos(ActiveBattlePokemon active) {
        Boss boss = BOSS_BATTLES.get(active.getBattle());
        return boss == null ? null : boss.getSendOutPos(active);
    }

    public static @Nullable Integer getMaxHealth(Pokemon pokemon) {
        Boss boss = get(pokemon);
        return boss == null ? null : boss.health.maxHp;
    }

    public static @Nullable PokemonEntity spawn(ServerLevel level, BossDef def, @Nullable String properties, Vec3 pos, float yaw,
                                                double hpPerTrainer, float scale, Boss.Rules rules) {
        if (properties == null) properties = def.properties;
        try {
            PokemonProperties parsed = PokemonProperties.Companion.parse(properties);
            PokemonEntity entity = parsed.createEntity(level, null);
            float ownScale = Objects.requireNonNullElse(parsed.getScaleModifier(), scale);
            entity.getPokemon().setScaleModifier(def.scale > 0 ? scale : ownScale);
            PokemonProperties.Companion.parse("uncatchable").apply(entity);
            entity.moveTo(pos.x, pos.y, pos.z, yaw, 0f);
            entity.setYHeadRot(yaw);
            entity.setYBodyRot(yaw);
            prepareEntity(entity);

            // Before it's in the world, onLoad would take it for a saved boss
            Boss boss = new Boss(entity, def, BossSave.createNew(def, "", hpPerTrainer, pos, yaw), rules);
            BOSSES.put(entity.getUUID(), boss);
            if (rules.startsHidden()) entity.setInvisible(true);
            level.addFreshEntity(entity);
            entity.refreshDimensions();
            Wormholes.LOGGER.debug("[boss] spawned {}", boss.describe());
            return entity;
        } catch (RuntimeException e) {
            Wormholes.LOGGER.error("Couldn't spawn boss '{}'", properties, e);
            return null;
        }
    }

    public static @Nullable PokemonEntity spawn(ServerLevel level, BossDef def, Vec3 pos, float yaw) {
        List<BossDef.Variant> variants = List.copyOf(def.variants.values());
        String variant = variants.isEmpty() ? "" : Util.getRandom(variants, level.getRandom()).properties();
        String properties = String.join(" ", def.spawnSpecies, def.properties, variant).trim();
        return spawn(level, def, properties, pos, yaw, def.getHpPerTrainer(), def.getScale(), Boss.Rules.NONE);
    }

    public static Boss makeBoss(PokemonEntity entity, BossDef def, @Nullable String variant, Boss.Rules rules) {
        return BOSSES.computeIfAbsent(entity.getUUID(), id -> {
            String variantName = Objects.requireNonNullElse(variant, "");
            BossSave save = BossSave.createNew(def, variantName, def.getHpPerTrainer(), entity.position(), entity.getYRot());
            return new Boss(entity, def, save, rules);
        });
    }

    public static void checkHardMode(Boss boss, ServerPlayer firstReady, AttachmentType<Boolean> beaten) {
        boolean isAlwaysOn = boss.level.getGameRules().getBoolean(Wormholes.ENABLE_HARD_BOSS_MODE);
        if (!boss.isHard() && (isAlwaysOn || firstReady.getAttachedOrElse(beaten, false))) startHardMode(boss);
    }

    private static void startHardMode(Boss boss) {
        Pokemon pokemon = boss.entity.getPokemon();
        if (pokemon.getLevel() < 100) pokemon.setLevel(100);
        String item = TYPE_BOOSTERS.getOrDefault(pokemon.getPrimaryType().getShowdownId(), "none");
        ItemStack stack = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("cobblemon", item)));
        if (!stack.isEmpty()) pokemon.swapHeldItem(stack, false, false);
        boss.setHard(true);
        boss.refreshBaseHp();
        Wormholes.LOGGER.debug("[boss] {} is in hard mode: level {}, holding {}", boss.getName().getString(), pokemon.getLevel(), item);
    }

    public static void release(PokemonEntity entity) {
        Boss boss = BOSSES.remove(entity.getUUID());
        if (boss != null) boss.close();
    }

    private static void prepareEntity(PokemonEntity entity) {
        entity.setNoAi(true);
        entity.setInvulnerable(true);
        entity.setPersistenceRequired();
        entity.addTag(Boss.TAG);
    }

    private static void onLoad(Entity entity, ServerLevel level) {
        boolean isKnown = !entity.getTags().contains(Boss.TAG) || BOSSES.containsKey(entity.getUUID());
        if (isKnown || !(entity instanceof PokemonEntity pokemon)) return;
        CompoundTag data = pokemon.getPokemon().getPersistentData().getCompound(Boss.DATA_TAG);
        BossSave save = BossSave.read(data, entity);
        if (data.isEmpty() || save.catching()) {
            entity.discard();
            return;
        }

        prepareEntity(pokemon);
        BossDef def = Objects.requireNonNullElseGet(BossDefs.get(save.def()), () -> BossDef.createEmpty(save.def()));
        Boss boss = new Boss(pokemon, def, save, Boss.Rules.NONE);
        boss.rounds.skipStartBoosts();
        BOSSES.put(entity.getUUID(), boss);
        Wormholes.LOGGER.debug("[boss] loaded {}", boss.describe());
    }

    private static void tick() {
        BossCatching.tick();
        for (Boss boss : getAll()) {
            if (boss.entity.isRemoved()) {
                BOSSES.remove(boss.entity.getUUID());
                boss.close();
                continue;
            }
            try {
                boss.tick();
            } catch (RuntimeException e) {
                Wormholes.LOGGER.error("Boss {} failed to tick", boss.getName().getString(), e);
            }
        }
    }
}
