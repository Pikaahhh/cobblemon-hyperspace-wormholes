package dev.hyperspacewormholes.wormholes.ride;

import com.cobblemon.mod.common.CobblemonEntities;
import com.cobblemon.mod.common.api.Priority;
import com.cobblemon.mod.common.api.battles.model.PokemonBattle;
import com.cobblemon.mod.common.api.events.CobblemonEvents;
import com.cobblemon.mod.common.api.pokeball.catching.CaptureContext;
import com.cobblemon.mod.common.api.pokemon.PokemonProperties;
import com.cobblemon.mod.common.api.pokemon.feature.StringSpeciesFeature;
import com.cobblemon.mod.common.battles.ActiveBattlePokemon;
import com.cobblemon.mod.common.battles.BattleRegistry;
import com.cobblemon.mod.common.battles.SuccessfulBattleStart;
import com.cobblemon.mod.common.battles.actor.PlayerBattleActor;
import com.cobblemon.mod.common.battles.pokemon.BattlePokemon;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.cobblemon.mod.common.net.messages.client.battle.BattleMusicPacket;
import com.cobblemon.mod.common.pokemon.Pokemon;
import com.cobblemon.mod.common.util.PlayerExtensionsKt;
import dev.hyperspacewormholes.wormholes.GameplayConfig;
import dev.hyperspacewormholes.wormholes.Wormholes;
import dev.hyperspacewormholes.wormholes.WormholesAdvancements;
import dev.hyperspacewormholes.wormholes.boss.Boss;
import dev.hyperspacewormholes.wormholes.boss.BossDef;
import dev.hyperspacewormholes.wormholes.boss.BossDefs;
import dev.hyperspacewormholes.wormholes.boss.Bosses;
import dev.hyperspacewormholes.wormholes.modes.Progression;
import dev.hyperspacewormholes.wormholes.network.BossTransitionPayload;
import dev.hyperspacewormholes.wormholes.network.NecrozmaScenePayload;
import dev.hyperspacewormholes.wormholes.network.UltraBurstPayload;
import dev.hyperspacewormholes.wormholes.world.Zone;
import kotlin.Unit;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** The Necrozma fight at the top of the Megalo Tower, from the first click to the catch. */
public final class NecrozmaFight {
    public static final String TAG = "hyperspace_wormholes.necrozma_boss";
    private static final String PRIZE_TAG = "hyperspace_wormholes.necrozma_prize";
    private static final int OWNER_GONE_TICKS = 600;
    public static final int ULTRA_BURST_TICKS = 466;
    public static final int ULTRA_FORM_TICKS = 223;
    private static final ResourceLocation BOSS_ID = Wormholes.id("necrozma_megalopolis");
    private static final String SPECIES = "species=cobblemon:necrozma";
    private static final int MAX_PARTY = 4;
    private static final double LOOK_RANGE = 48, NEARBY_RANGE = 160;
    private static final Vec3 STAIRS = new Vec3(0, 0, -1), ACROSS = new Vec3(1, 0, 0);
    private static final double BOSS_BACK = 5.0, TRAINER_OUT = 7.2, POKEMON_OUT = 2.5, POKEMON_SPREAD = 1.25;
    private static final double CHALLENGER_AHEAD = 1, GROUP_GAP = 1.5, RIM = 9.0, RIM_FROM = 4, RIM_TO = 13, RIM_STEP = 0.125;
    private static final double[][] SEATS = {{0}, {-2, 2}, {-3.6, 0, 3.6}, {-5.1, -1.7, 1.7, 5.1}};
    private static final int FLASH = 8, CLOSE = 12, OPEN = 12, OPENING_HOLD = 30;
    private static final BossTransitionPayload OUT = new BossTransitionPayload(true, 0, 24, 12, 24, 0);
    private static final BossTransitionPayload BACK = new BossTransitionPayload(false, 0, 12, 20, 12, 0);
    private static final int BURST_AT = OUT.black() + OUT.hold();
    private static final int BACK_AT = BURST_AT + ULTRA_BURST_TICKS;
    private static final int BACK_DONE = BACK_AT + BACK.length();
    private static final float TURN_STEP = 8, AIM_STEP = 15;
    private static final int RETRY_TICKS = 200;
    private static final String MSD_EFFECT = "com.github.yajatkaul.mega_showdown.api.codec.Effect";
    private static final int START_GRACE_TICKS = 200, EMPTY_TICKS = 100;

    private enum Stage { WAITING, OPENING, BATTLE, BURST, DEFEAT, CATCH }

    private static final class Fight {
        final ServerLevel level;
        final Vec3 spot, arrival;
        final boolean shiny;
        final boolean dusk;
        Stage stage = Stage.WAITING;
        int ticks, age, empty;
        long retryAt;
        boolean poweredDown;
        @Nullable PokemonEntity boss;
        @Nullable BossDef.Form form;
        @Nullable UUID challenger;
        BossTransitionPayload opening = opening(BossDef.empty(BOSS_ID));
        final List<Entity> hidden = new ArrayList<>();
        final Set<Entity> stilled = new HashSet<>();
        final Map<PokemonEntity, UUID> prizes = new LinkedHashMap<>();
        final Map<UUID, Integer> away = new HashMap<>();
        final Set<UUID> ready = new LinkedHashSet<>();
        final List<UUID> party = new ArrayList<>();

        Fight(ServerLevel level, Vec3 spot, Vec3 arrival, boolean shiny, boolean dusk) {
            this.level = level;
            this.spot = spot;
            this.arrival = arrival;
            this.shiny = shiny;
            this.dusk = dusk;
        }

        String variant() {
            return dusk ? "dusk" : "dawn";
        }
    }

    private static final List<Fight> FIGHTS = new ArrayList<>();
    private static final Map<Entity, UUID> PRIZES = new HashMap<>();
    private static @Nullable Entity spawning;

    private NecrozmaFight() {}

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(NecrozmaFight::tick);
        ServerEntityEvents.ENTITY_LOAD.register(NecrozmaFight::onLoad);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            FIGHTS.clear();
            PRIZES.clear();
        });
        UseEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
            if (world.isClientSide() || !(player instanceof ServerPlayer clicker)) return InteractionResult.PASS;
            for (Fight fight : FIGHTS) {
                if (fight.boss != entity) continue;
                if (hand == InteractionHand.MAIN_HAND) markReady(fight, clicker);
                return InteractionResult.SUCCESS;
            }
            return InteractionResult.PASS;
        });
        CobblemonEvents.THROWN_POKEBALL_HIT.subscribe(Priority.HIGHEST, event -> {
            UUID owner = PRIZES.get(event.getPokemon());
            boolean ownBall = event.getPokeBall().getOwner() instanceof ServerPlayer thrower && thrower.getUUID().equals(owner);
            if (owner != null && !ownBall) {
                event.cancel();
                return Unit.INSTANCE;
            }
            if (!event.getPokemon().getTags().contains(TAG) || isPrize(event.getPokemon())) return Unit.INSTANCE;
            event.cancel();
            if (event.getPokeBall().getOwner() instanceof ServerPlayer thrower) {
                thrower.sendSystemMessage(Component.translatable("hyperspace_wormholes.necrozma.ball_knocked")
                        .withStyle(ChatFormatting.RED));
            }
            return Unit.INSTANCE;
        });
        CobblemonEvents.POKE_BALL_CAPTURE_CALCULATED.subscribe(Priority.LOWEST, event -> {
            if (isPrize(event.getPokemonEntity())) event.setCaptureResult(new CaptureContext(4, true, false));
            return Unit.INSTANCE;
        });
    }

    static void arrive(ServerLevel level, Zone zone, Vec3 arrival, @Nullable String properties) {
        if (zone.spot() == null) return;
        Vec3 spot = zone.standOn(zone.spot());
        for (Fight fight : FIGHTS) {
            if (fight.level == level && fight.spot.distanceToSqr(spot) < 1) return;
        }
        Fight fight = new Fight(level, spot, arrival, properties != null && properties.contains("shiny=true"),
                level.getRandom().nextBoolean());
        fight.boss = spawn(fight, arrival);
        if (fight.boss == null) return;
        FIGHTS.add(fight);
        Wormholes.LOGGER.debug("[necrozma] {} Necrozma waits at {}", fight.variant(), spot);
    }

    public static boolean isBoss(Entity entity) {
        return !entity.level().isClientSide() && entity.getTags().contains(TAG);
    }

    public static boolean holdsUp(Pokemon pokemon) {
        PokemonEntity entity = pokemon.getEntity();
        return entity != null && !entity.isRemoved() && !entity.level().isClientSide() && pokemon.isWild()
                && entity.getTags().contains(TAG);
    }

    public static boolean inScene(ServerPlayer player) {
        for (Fight fight : FIGHTS) {
            if ((fight.stage == Stage.OPENING || fight.stage == Stage.BURST || fight.stage == Stage.DEFEAT)
                    && fight.party.contains(player.getUUID())) return true;
        }
        return false;
    }

    private static boolean isPrize(PokemonEntity entity) {
        return PRIZES.containsKey(entity);
    }

    public static void prize(PokemonEntity copy, UUID owner) {
        PRIZES.put(copy, owner);
    }

    public static void forgetPrize(PokemonEntity copy) {
        PRIZES.remove(copy);
    }

    static @Nullable UUID prizeOwner(Entity entity) {
        return PRIZES.isEmpty() || !(entity instanceof PokemonEntity) ? null : PRIZES.get(entity);
    }

    private static void onLoad(Entity entity, ServerLevel level) {
        if (entity == spawning || !(entity instanceof PokemonEntity)) return;
        boolean leftoverPrize = entity.getTags().contains(PRIZE_TAG) && !PRIZES.containsKey(entity);
        boolean leftoverBoss = entity.getTags().contains(TAG) && FIGHTS.stream().noneMatch(fight -> fight.boss == entity);
        if (leftoverPrize || leftoverBoss) entity.discard();
    }

    private static BossDef def() {
        BossDef def = BossDefs.get(BOSS_ID);
        if (def == null) {
            Wormholes.LOGGER.error("No boss data {} for the Megalopolis Necrozma; it fights with Cobblemon's defaults", BOSS_ID);
            def = BossDef.empty(BOSS_ID);
        }
        return def;
    }

    private static void tick(MinecraftServer server) {
        for (Iterator<Fight> it = FIGHTS.iterator(); it.hasNext(); ) {
            Fight fight = it.next();
            fight.age++;
            boolean anyone = fight.level.players().stream().anyMatch(p -> !p.isSpectator());
            fight.empty = anyone ? 0 : fight.empty + 1;
            if (fight.age > START_GRACE_TICKS && fight.empty > EMPTY_TICKS) {
                unhide(fight);
                clearPrizes(fight);
                removeBoss(fight);
                it.remove();
                continue;
            }
            if (step(fight)) it.remove();
        }
    }

    private static boolean step(Fight fight) {
        fight.ticks++;
        switch (fight.stage) {
            case WAITING -> {
                if (fight.boss == null || fight.boss.isRemoved()) fight.boss = spawn(fight, idleLook(fight));
                if (fight.boss == null) return true;
                turnTowards(fight.boss, idleLook(fight), TURN_STEP);
                if (fight.ready.isEmpty()) return false;
                List<ServerPlayer> present = nearbyPlayers(fight);
                fight.ready.removeIf(id -> present.stream().noneMatch(p -> p.getUUID().equals(id)));
                if (fight.ready.isEmpty()) return false;
                if (fight.ready.size() >= MAX_PARTY || present.stream().allMatch(p -> fight.ready.contains(p.getUUID()))) start(fight);
            }
            case OPENING -> {
                if (fight.ticks < fight.opening.black()) return false;
                placeFighters(fight);
                startBattle(fight);
            }
            case BATTLE -> {
                Boss boss = fight.boss == null ? null : Bosses.of(fight.boss);
                if (boss != null && !fight.boss.isRemoved() && !fight.boss.isBusy() && boss.phase() == Boss.Phase.FIGHT) {
                    Entity aim = boss.aimedAt();
                    turnTowards(fight.boss, aim != null ? aim.position() : fight.boss.position().add(STAIRS), AIM_STEP);
                }
                if (boss != null && !boss.battles().isEmpty()) return false;
                if (boss != null && boss.phase() == Boss.Phase.CATCH) {
                    BossDef def = def();
                    setStage(fight, Stage.DEFEAT);
                    recallFor(fight);
                    placeForCutscene(fight);
                    sendNear(fight, new NecrozmaScenePayload(NecrozmaScenePayload.DEFEAT, fight.boss.getId(), def.defeatTicks,
                            ground(fight, fight.spot), stairsYaw(fight)));
                    Wormholes.LOGGER.debug("[necrozma] defeat scene for {} ticks, base form at {}",
                            def.defeatTicks, def.defeatFormTicks);
                    return false;
                }
                resetAfterLoss(fight);
            }
            case BURST -> tickBurst(fight);
            case DEFEAT -> {
                if (fight.boss == null || fight.boss.isRemoved()) return true;
                BossDef def = def();
                BossDef.DefeatEffect effect = def.defeatEffect;
                if (effect != null && fight.ticks == Math.min(effect.at(), def.defeatTicks)) {
                    fight.poweredDown = powerDown(fight, effect);
                }
                if (fight.poweredDown) holdStill(fight.boss);
                if (fight.ticks == Math.min(def.defeatFormTicks, def.defeatTicks)) {
                    Bosses.release(fight.boss);
                    weaken(fight, !fight.poweredDown, def);
                }
                if (fight.ticks < def.defeatTicks) return false;
                if (isFused(fight.boss)) {
                    Wormholes.LOGGER.warn(
                            "[necrozma] Necrozma didn't take its own form back by the end of its defeat scene (aspects {}), so it is set",
                            fight.boss.getPokemon().getAspects());
                    new StringSpeciesFeature("prism_fusion", "none").apply(fight.boss);
                    fight.boss.refreshDimensions();
                }
                unhide(fight);
                spawnPrizes(fight);
                setStage(fight, Stage.CATCH);
                Wormholes.LOGGER.debug("[necrozma] catch phase: {} Necrozma, one each for {}", fight.prizes.size(),
                        fight.prizes.values().stream().map(id -> playerName(fight, id)).toList());
            }
            case CATCH -> {
                for (Iterator<Map.Entry<PokemonEntity, UUID>> it = fight.prizes.entrySet().iterator(); it.hasNext(); ) {
                    Map.Entry<PokemonEntity, UUID> prize = it.next();
                    PokemonEntity copy = prize.getKey();
                    UUID owner = prize.getValue();
                    ServerPlayer player = fight.level.getServer().getPlayerList().getPlayer(owner);
                    boolean here = player != null && player.level() == fight.level;
                    int gone = here ? 0 : fight.away.merge(owner, 1, Integer::sum);
                    if (here) fight.away.remove(owner);
                    if (!copy.isRemoved() && gone > OWNER_GONE_TICKS) {
                        copy.discard();
                        Wormholes.LOGGER.debug("[necrozma] {} left the summit, so their Necrozma is gone", playerName(fight, owner));
                    } else if (copy.isRemoved()) {
                        Wormholes.LOGGER.debug("[necrozma] the Necrozma of {} is caught or gone", playerName(fight, owner));
                    }
                    if (copy.isRemoved()) {
                        it.remove();
                        PRIZES.remove(copy);
                        fight.away.remove(owner);
                        continue;
                    }
                    holdStill(copy);
                    faceStairs(fight, copy);
                }
                if (!fight.prizes.isEmpty()) return false;
                Wormholes.LOGGER.debug("[necrozma] every Necrozma is caught or gone; the summit is back to normal");
                return true;
            }
        }
        return false;
    }

    private static void spawnPrizes(Fight fight) {
        PokemonEntity real = fight.boss;
        if (real == null) return;
        Vec3 at = real.position();
        float yaw = stairsYaw(fight);
        List<ServerPlayer> catchers = GameplayConfig.get().bossCatches ? partyPlayers(fight) : List.of();
        for (ServerPlayer player : catchers) {
            try {
                Pokemon pokemon = real.getPokemon().clone(true, fight.level.registryAccess());
                pokemon.getPersistentData().remove(Boss.DATA);
                PokemonEntity copy = new PokemonEntity(fight.level, pokemon, CobblemonEntities.POKEMON);
                copy.moveTo(at.x, at.y, at.z, yaw, 0f);
                copy.setYHeadRot(yaw);
                copy.setYBodyRot(yaw);
                copy.setNoAi(true);
                copy.setInvulnerable(true);
                copy.addTag(PRIZE_TAG);
                copy.addTag(WormholeDestinations.STAYS_PUT);
                copy.getEntityData().set(PokemonEntity.getUNBATTLEABLE(), true);
                PokemonProperties.Companion.parse("uncatchable=false").apply(copy);
                UltraStays.keep(fight.level, copy);
                PRIZES.put(copy, player.getUUID());
                fight.prizes.put(copy, player.getUUID());
                spawning = copy;
                try {
                    fight.level.addFreshEntity(copy);
                } finally {
                    spawning = null;
                }
            } catch (RuntimeException e) {
                Wormholes.LOGGER.error("[necrozma] couldn't make the Necrozma of {}", player.getName().getString(), e);
            }
        }
        Bosses.release(real);
        real.discard();
        fight.boss = null;
    }

    private static float stairsYaw(Fight fight) {
        return WildsShadows.facing(fight.spot, fight.spot.add(STAIRS));
    }

    private static void faceStairs(Fight fight, PokemonEntity entity) {
        float yaw = stairsYaw(fight);
        if (entity.getYRot() != yaw || entity.yBodyRot != yaw || entity.getYHeadRot() != yaw) face(entity, yaw);
    }

    private static void face(PokemonEntity entity, float yaw) {
        entity.setYRot(yaw);
        entity.setYBodyRot(yaw);
        entity.setYHeadRot(yaw);
    }

    private static void clearPrizes(Fight fight) {
        for (PokemonEntity copy : fight.prizes.keySet()) {
            PRIZES.remove(copy);
            discard(copy);
        }
        fight.prizes.clear();
        fight.away.clear();
    }

    private static String playerName(Fight fight, UUID id) {
        ServerPlayer player = fight.level.getServer().getPlayerList().getPlayer(id);
        return player != null ? player.getName().getString() : id.toString();
    }

    private static void setStage(Fight fight, Stage stage) {
        fight.stage = stage;
        fight.ticks = 0;
    }

    private static void resetAfterLoss(Fight fight) {
        unhide(fight);
        removeBoss(fight);
        fight.boss = spawn(fight, lookAt(fight));
        fight.retryAt = fight.level.getGameTime() + RETRY_TICKS;
        Wormholes.LOGGER.debug("[necrozma] the party lost; a fresh fused Necrozma waits");
        fight.party.clear();
        setStage(fight, Stage.WAITING);
    }

    private static void markReady(Fight fight, ServerPlayer player) {
        if (fight.stage != Stage.WAITING || fight.boss == null || player.isSpectator() || !player.isAlive()) return;
        if (fight.level.getGameTime() < fight.retryAt) return;
        if (BattleRegistry.getBattleByParticipatingPlayer(player) != null) return;
        if (!canBattle(player)) {
            player.sendSystemMessage(Component.translatable("hyperspace_wormholes.boss.no_pokemon")
                    .withStyle(ChatFormatting.RED));
            return;
        }
        if (!fight.ready.contains(player.getUUID()) && fight.ready.size() >= MAX_PARTY) return;
        fight.ready.add(player.getUUID());
        List<ServerPlayer> present = nearbyPlayers(fight);
        int needed = Math.min(MAX_PARTY, present.size());
        if (fight.ready.size() >= needed) return;
        Component line = Component.translatable("hyperspace_wormholes.boss.ready", player.getName(), fight.ready.size(), needed)
                .withStyle(ChatFormatting.GOLD);
        for (ServerPlayer p : present) p.sendSystemMessage(line);
    }

    private static boolean canBattle(ServerPlayer player) {
        return PlayerExtensionsKt.party(player).toBattleTeam(false, false, null).stream().anyMatch(p -> p.getHealth() > 0);
    }

    private static List<ServerPlayer> nearbyPlayers(Fight fight) {
        List<ServerPlayer> out = new ArrayList<>();
        for (ServerPlayer player : fight.level.players()) {
            if (!player.isSpectator() && player.isAlive() && near(fight, player)) out.add(player);
        }
        return out;
    }

    private static boolean near(Fight fight, ServerPlayer player) {
        return player.distanceToSqr(fight.spot) <= NEARBY_RANGE * NEARBY_RANGE;
    }

    private static void start(Fight fight) {
        fight.party.clear();
        fight.party.addAll(fight.ready);
        fight.ready.clear();
        fight.challenger = fight.party.getFirst();
        recallFor(fight);
        BossDef def = def();
        fight.opening = opening(def);
        ResourceLocation music = music(def, fight);
        for (ServerPlayer player : partyPlayers(fight)) {
            if (music != null) new BattleMusicPacket(music, 1f, 1f, true).sendToPlayer(player);
            ServerPlayNetworking.send(player, fight.opening);
        }
        Wormholes.LOGGER.debug("[necrozma] opening: {} with {} from its first tick", fight.opening, music);
        setStage(fight, Stage.OPENING);
    }

    private static BossTransitionPayload opening(BossDef def) {
        int total = (int) Math.round(def.openingSeconds * 20);
        int hold = total > 0 ? Math.max(1, total - FLASH - CLOSE - OPEN) : OPENING_HOLD;
        return new BossTransitionPayload(false, FLASH, CLOSE, hold, OPEN, 0);
    }

    private static @Nullable ResourceLocation music(BossDef def, Fight fight) {
        BossDef.Variant variant = def.variant(fight.variant());
        return variant != null && variant.music() != null ? variant.music() : def.music;
    }

    private static Vec3 bossSpot(Fight fight) {
        return fight.spot.subtract(STAIRS.scale(BOSS_BACK));
    }

    private static void placeFighters(Fight fight) {
        if (fight.boss == null || fight.party.isEmpty()) return;
        Vec3 boss = ground(fight, bossSpot(fight));
        Vec3 trainers = fight.spot.add(STAIRS.scale(TRAINER_OUT));
        fight.boss.setNoGravity(false);
        WildsShadows.place(fight.boss, boss, WildsShadows.facing(boss, trainers));
        for (ServerPlayer player : partyPlayers(fight)) {
            int index = fight.party.indexOf(player.getUUID());
            Vec3 at = trainerSpot(fight, index);
            player.teleportTo(fight.level, at.x, at.y, at.z, Set.of(), WildsShadows.facing(at, boss), 0f);
            for (PokemonEntity out : sentOut(player)) {
                Vec3 seat = ground(fight, pokemonSpot(fight, index));
                out.getNavigation().stop();
                WildsShadows.place(out, seat, WildsShadows.facing(seat, boss));
            }
        }
    }

    private static void placeForCutscene(Fight fight) {
        if (fight.boss == null) return;
        fight.boss.setNoGravity(false);
        WildsShadows.place(fight.boss, ground(fight, fight.spot), stairsYaw(fight));
        List<ServerPlayer> players = partyPlayers(fight);
        List<Vec3> spots = new ArrayList<>();
        for (int i = 0; i < players.size(); i++) {
            ServerPlayer player = players.get(i);
            double angle = (i - (players.size() - 1) / 2.0) * GROUP_GAP / RIM;
            Vec3 out = STAIRS.scale(Math.cos(angle)).add(ACROSS.scale(Math.sin(angle)));
            Vec3 at = ground(fight, fight.spot.add(out.scale(rim(fight, fight.spot, out))));
            player.teleportTo(fight.level, at.x, at.y, at.z, Set.of(), WildsShadows.facing(at, fight.spot), 0f);
            spots.add(at);
        }
        hide(fight);
        Wormholes.LOGGER.debug("[necrozma] cutscene layout: Necrozma at {}, {} trainers on the stage rim at {}",
                fight.spot, players.size(), spots);
    }

    private static Vec3 ground(Fight fight, Vec3 at) {
        int top = Mth.floor(fight.spot.y) + 2;
        for (int y = top; y > top - 12; y--) {
            BlockPos feet = BlockPos.containing(at.x, y, at.z);
            if (!isSolid(fight, feet.below()) || isSolid(fight, feet.above())) continue;
            VoxelShape shape = fight.level.getBlockState(feet).getCollisionShape(fight.level, feet);
            if (shape.max(Direction.Axis.Y) > 0.5) continue;
            return new Vec3(at.x, y + (shape.isEmpty() ? 0 : shape.max(Direction.Axis.Y)), at.z);
        }
        return at;
    }

    private static boolean isSolid(Fight fight, BlockPos pos) {
        return !fight.level.getBlockState(pos).getCollisionShape(fight.level, pos).isEmpty();
    }

    private static List<PokemonEntity> sentOut(ServerPlayer player) {
        List<PokemonEntity> out = new ArrayList<>();
        PokemonBattle battle = BattleRegistry.getBattleByParticipatingPlayer(player);
        if (battle == null) return out;
        for (ActiveBattlePokemon active : battle.getActivePokemon()) {
            BattlePokemon pokemon = active.getBattlePokemon();
            if (pokemon == null || !(pokemon.getActor() instanceof PlayerBattleActor)) continue;
            PokemonEntity entity = pokemon.getEntity();
            if (entity != null && !entity.isRemoved()) out.add(entity);
        }
        return out;
    }

    private static void hide(Fight fight) {
        for (ServerPlayer player : partyPlayers(fight)) {
            for (PokemonEntity out : sentOut(player)) {
                if (out.isInvisible()) continue;
                out.setInvisible(true);
                fight.hidden.add(out);
                if (!out.isNoAi()) {
                    out.setNoAi(true);
                    out.getNavigation().stop();
                    out.setDeltaMovement(Vec3.ZERO);
                    fight.stilled.add(out);
                }
            }
        }
    }

    private static void unhide(Fight fight) {
        for (Entity entity : fight.hidden) {
            if (!entity.isRemoved()) entity.setInvisible(false);
        }
        for (Entity entity : fight.stilled) {
            if (!entity.isRemoved() && entity instanceof PokemonEntity pokemon) pokemon.setNoAi(false);
        }
        fight.hidden.clear();
        fight.stilled.clear();
    }

    private static double seat(Fight fight, int index) {
        double[] seats = SEATS[Math.min(fight.party.size(), SEATS.length) - 1];
        return seats[Math.min(index, seats.length - 1)];
    }

    private static Vec3 trainerSpot(Fight fight, int index) {
        return fight.spot.add(STAIRS.scale(seatOut(fight, index))).add(ACROSS.scale(seat(fight, index)));
    }

    private static Vec3 pokemonSpot(Fight fight, int index) {
        return fight.spot.add(STAIRS.scale(POKEMON_OUT + seatOut(fight, index) - TRAINER_OUT))
                .add(ACROSS.scale(seat(fight, index) * POKEMON_SPREAD));
    }

    private static double seatOut(Fight fight, int index) {
        double out = trainerOut(fight, seat(fight, index));
        if (index < 0 || index >= fight.party.size() || !fight.party.get(index).equals(fight.challenger)) return out;
        double back = 0;
        for (int i = 0; i < fight.party.size(); i++) {
            if (i != index) back = Math.max(back, trainerOut(fight, seat(fight, i)));
        }
        return back > 0 ? Math.max(TRAINER_OUT, back - CHALLENGER_AHEAD) : out;
    }

    private static double trainerOut(Fight fight, double across) {
        return Math.max(TRAINER_OUT, rim(fight, fight.spot.add(ACROSS.scale(across)), STAIRS));
    }

    private static double rim(Fight fight, Vec3 from, Vec3 dir) {
        double first = -1, last = -1;
        for (double d = RIM_FROM; d <= RIM_TO; d += RIM_STEP) {
            Vec3 at = from.add(dir.scale(d));
            BlockPos floor = BlockPos.containing(at.x, fight.spot.y - 0.5, at.z);
            if (fight.level.getBlockState(floor).is(Blocks.POLISHED_ANDESITE)) {
                if (first < 0) first = d;
                last = d;
            } else if (first >= 0) {
                break;
            }
        }
        return first < 0 ? RIM : (first + last) / 2;
    }

    private static List<ServerPlayer> partyPlayers(Fight fight) {
        List<ServerPlayer> out = new ArrayList<>();
        for (UUID id : fight.party) {
            ServerPlayer player = fight.level.getServer().getPlayerList().getPlayer(id);
            if (player != null && player.level() == fight.level && player.isAlive() && !player.isSpectator()) out.add(player);
        }
        return out;
    }

    private static void startBattle(Fight fight) {
        List<ServerPlayer> players = partyPlayers(fight);
        if (fight.boss == null || fight.boss.isRemoved() || players.isEmpty()) {
            fight.party.clear();
            setStage(fight, Stage.WAITING);
            return;
        }
        fight.challenger = players.getFirst().getUUID();
        Boss boss = Bosses.adopt(fight.boss, def(), fight.variant(), new Rules(fight));
        if (!boss.hard() && wantsHardMode(players.getFirst())) Bosses.harden(boss);
        fight.boss.setNoGravity(false);
        int joined = 0;
        for (ServerPlayer player : players) {
            int index = fight.party.indexOf(player.getUUID());
            boss.reserve(player.getUUID(), pokemonSpot(fight, index), trainerSpot(fight, index));
            if (boss.join(player, null) instanceof SuccessfulBattleStart) joined++;
        }
        if (joined == 0) {
            Bosses.release(fight.boss);
            for (ServerPlayer player : players) new BattleMusicPacket(null, 1f, 1f, true).sendToPlayer(player);
            fight.retryAt = fight.level.getGameTime() + RETRY_TICKS;
            fight.party.clear();
            setStage(fight, Stage.WAITING);
            return;
        }
        Wormholes.LOGGER.debug("[necrozma] fight started: {} ({}) against {} trainers", fight.variant(), def().id, joined);
        setStage(fight, Stage.BATTLE);
    }

    private static boolean wantsHardMode(ServerPlayer player) {
        return player.server.getGameRules().getBoolean(Wormholes.ENABLE_HARD_BOSS_MODE)
                || player.getAttachedOrElse(Wormholes.NECROZMA_BEATEN, false);
    }

    private static void tickBurst(Fight fight) {
        Boss boss = fight.boss == null ? null : Bosses.of(fight.boss);
        if (boss == null || boss.battles().isEmpty() || fight.form == null) {
            if (boss != null) boss.resume();
            resetAfterLoss(fight);
            return;
        }
        BossDef def = def();
        int sceneTick = fight.ticks - 1;
        if (sceneTick == 0) {
            for (ServerPlayer player : partyPlayers(fight)) {
                new BattleMusicPacket(null, 1f, 1f, true).sendToPlayer(player);
                ServerPlayNetworking.send(player, OUT.hidingUi(BACK_AT - OUT.length() + 2));
            }
            Wormholes.LOGGER.debug("[necrozma] transformation: music fading, transition out");
        } else if (sceneTick == OUT.black()) {
            placeForCutscene(fight);
        } else if (sceneTick == BURST_AT) {
            sendNear(fight, new UltraBurstPayload(fight.boss.getId(), ULTRA_BURST_TICKS));
            Wormholes.LOGGER.debug("[necrozma] Ultra Burst scene for {} ticks", ULTRA_BURST_TICKS);
        } else if (sceneTick == BURST_AT + ULTRA_FORM_TICKS) {
            boss.applyForm(fight.form);
        } else if (sceneTick == BACK_AT) {
            for (ServerPlayer player : partyPlayers(fight)) {
                ServerPlayNetworking.send(player, BACK.hidingUi(def.powerUpTicks(fight.form)));
            }
        } else if (sceneTick == BACK_AT + BACK.black()) {
            unhide(fight);
            placeFighters(fight);
        } else if (sceneTick == BACK_DONE) {
            ResourceLocation music = fight.form.music();
            for (ServerPlayer player : partyPlayers(fight)) {
                if (music != null) new BattleMusicPacket(music, 1f, 1f, true).sendToPlayer(player);
            }
            boss.powerUp(fight.form.boosts());
            sendNear(fight, new NecrozmaScenePayload(NecrozmaScenePayload.POWER_UP, fight.boss.getId(), def.powerUpTicks(fight.form)));
            Wormholes.LOGGER.debug("[necrozma] Ultra Necrozma's theme {} and power-up scene for {} ticks",
                    music, def.powerUpTicks(fight.form));
        } else if (sceneTick >= BACK_DONE + def.powerUpTicks(fight.form)) {
            boss.resume();
            setStage(fight, Stage.BATTLE);
            Wormholes.LOGGER.debug("[necrozma] the battles carry on");
        }
    }

    private static final class Rules implements Boss.Rules {
        private final Fight fight;

        Rules(Fight fight) {
            this.fight = fight;
        }

        @Override
        public boolean defeated(Boss boss) {
            boss.endAllAsWins();
            for (ServerPlayer player : boss.players()) player.setAttached(Wormholes.NECROZMA_BEATEN, true);
            for (ServerPlayer player : boss.players()) Progression.necrozmaDefeated(player);
            for (ServerPlayer player : boss.players()) WormholesAdvancements.ultraNecrozma(player);
            return true;
        }

        @Override
        public boolean saved() {
            return false;
        }

        @Override
        public float fleeDistance(float usual) {
            return -1;
        }

        @Override
        public boolean formChange(Boss boss, BossDef.Form form) {
            if (fight.stage != Stage.BATTLE) return false;
            fight.form = form;
            setStage(fight, Stage.BURST);
            return true;
        }
    }

    private static boolean powerDown(Fight fight, BossDef.DefeatEffect effect) {
        if (fight.boss == null || effect.id().isEmpty()) return false;
        try {
            Class<?> type = Class.forName(MSD_EFFECT);
            Object found = type.getMethod("getEffect", String.class).invoke(null, effect.id());
            if (found == null) throw new IllegalStateException("no effect " + effect.id());
            type.getMethod("applyEffects", Pokemon.class, List.class, Optional.class, PokemonEntity.class)
                    .invoke(found, fight.boss.getPokemon(), effect.aspects(), Optional.empty(), null);
            Wormholes.LOGGER.debug("[necrozma] power-down effect {} started ({})", effect.id(), effect.aspects());
            return true;
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            Wormholes.LOGGER.warn("[necrozma] couldn't start the power-down effect {}, so its form is set directly", effect.id(), e);
            return false;
        }
    }

    private static void holdStill(PokemonEntity entity) {
        if (!entity.isNoAi()) entity.setNoAi(true);
    }

    private static boolean isFused(PokemonEntity entity) {
        return entity.getPokemon().getAspects().stream()
                .anyMatch(aspect -> aspect.endsWith("-fusion") && !aspect.equals("none-fusion"));
    }

    private static void weaken(Fight fight, boolean setForm, BossDef def) {
        if (fight.boss == null) return;
        if (setForm) new StringSpeciesFeature("prism_fusion", "none").apply(fight.boss);
        String properties = def.defeatedProperties;
        if (!setForm && properties != null) properties = properties.replaceAll("(^|\\s)prism_fusion=\\S*", " ").trim();
        PokemonProperties.Companion.parse((properties != null ? properties : "") + " uncatchable=false").apply(fight.boss);
        fight.boss.getPokemon().removeHeldItem();
        fight.boss.getPokemon().heal();
        fight.boss.setBattleId(null);
        fight.boss.refreshDimensions();
        if (setForm && isFused(fight.boss)) {
            Wormholes.LOGGER.warn("Necrozma didn't take its own form back (aspects {})", fight.boss.getPokemon().getAspects());
        }
        Wormholes.LOGGER.debug("[necrozma] weakened and catchable: {}", fight.boss.getPokemon().getAspects());
    }

    private static void recallFor(Fight fight) {
        for (ServerPlayer player : partyPlayers(fight)) {
            for (Pokemon pokemon : PlayerExtensionsKt.party(player)) {
                PokemonEntity out = pokemon.getEntity();
                if (out != null && !out.isRemoved()) out.recallWithAnimation();
            }
        }
    }

    private static void sendNear(Fight fight, CustomPacketPayload payload) {
        for (ServerPlayer player : fight.level.players()) {
            if (near(fight, player) && ServerPlayNetworking.canSend(player, payload.type())) {
                ServerPlayNetworking.send(player, payload);
            }
        }
    }

    private static @Nullable PokemonEntity spawn(Fight fight, Vec3 lookAt) {
        BossDef def = def();
        BossDef.Variant variant = def.variant(fight.variant());
        String properties = SPECIES + " " + def.properties + (variant != null ? " " + variant.properties() : "")
                + " uncatchable shiny=" + fight.shiny;
        try {
            PokemonEntity entity = PokemonProperties.Companion.parse(properties).createEntity(fight.level);
            if (def.scale > 0) entity.getPokemon().setScaleModifier(def.scale);
            WildsShadows.place(entity, fight.spot, WildsShadows.facing(fight.spot, lookAt));
            entity.setNoAi(true);
            entity.setInvulnerable(true);
            entity.addTag(TAG);
            entity.addTag(WormholeDestinations.STAYS_PUT);
            UltraStays.keep(fight.level, entity);
            entity.getEntityData().set(PokemonEntity.getUNBATTLEABLE(), true);
            spawning = entity;
            try {
                fight.level.addFreshEntity(entity);
            } finally {
                spawning = null;
            }
            return entity;
        } catch (RuntimeException e) {
            Wormholes.LOGGER.error("Couldn't spawn the Megalopolis Necrozma '{}'", properties, e);
            return null;
        }
    }

    private static void discard(@Nullable Entity entity) {
        if (entity != null && !entity.isRemoved()) entity.discard();
    }

    private static void removeBoss(Fight fight) {
        if (fight.boss != null) Bosses.release(fight.boss);
        discard(fight.boss);
    }

    private static void turnTowards(PokemonEntity entity, Vec3 at, float step) {
        float want = WildsShadows.facing(entity.position(), at);
        float yawLeft = Mth.wrapDegrees(want - entity.getYRot());
        float bodyYawLeft = Mth.wrapDegrees(want - entity.yBodyRot);
        if (Math.abs(yawLeft) < 0.01f && Math.abs(bodyYawLeft) < 0.01f) return;
        face(entity, entity.getYRot() + Mth.clamp(yawLeft, -step, step));
    }

    private static @Nullable ServerPlayer challenger(Fight fight) {
        if (fight.challenger == null) return null;
        for (ServerPlayer player : fight.level.players()) {
            if (player.getUUID().equals(fight.challenger) && player.isAlive()) return player;
        }
        return null;
    }

    private static Vec3 idleLook(Fight fight) {
        ServerPlayer nearest = null;
        double best = LOOK_RANGE * LOOK_RANGE;
        for (ServerPlayer player : fight.level.players()) {
            if (player.isSpectator() || !player.isAlive()) continue;
            double dx = player.getX() - fight.spot.x, dz = player.getZ() - fight.spot.z;
            double distance = dx * dx + dz * dz;
            if (distance <= best) {
                nearest = player;
                best = distance;
            }
        }
        return nearest != null ? nearest.position() : fight.arrival;
    }

    private static Vec3 lookAt(Fight fight) {
        ServerPlayer player = challenger(fight);
        return player != null ? player.position() : idleLook(fight);
    }
}
