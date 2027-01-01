package dev.hyperspacewormholes.wormholes.modes;

import com.cobblemon.mod.common.api.Priority;
import com.cobblemon.mod.common.api.battles.model.PokemonBattle;
import com.cobblemon.mod.common.api.events.CobblemonEvents;
import com.cobblemon.mod.common.api.pokemon.PokemonProperties;
import com.cobblemon.mod.common.battles.*;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.cobblemon.mod.common.pokemon.Pokemon;
import com.cobblemon.mod.common.util.PlayerExtensionsKt;
import dev.hyperspacewormholes.wormholes.Wormholes;
import dev.hyperspacewormholes.wormholes.boss.*;
import dev.hyperspacewormholes.wormholes.network.BossTransitionPayload;
import dev.hyperspacewormholes.wormholes.ride.*;
import java.util.*;
import kotlin.Unit;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.apache.commons.lang3.ObjectUtils;
import org.jetbrains.annotations.Nullable;

public final class Minibosses {
    private static final String MINIBOSS_TAG = "hyperspace_wormholes.miniboss";
    private static final int VANISH_TICKS = 200;
    private static final int KEEP_APART_INTERVAL = 5;
    private static final int FACE_TICKS = 60;
    private static final int FACE_INTERVAL = 5;
    private static final double MAX_OPENING_DISTANCE = 48;
    private static final BossTransitionPayload OPENING = new BossTransitionPayload(false, 8, 12, 16, 12, 0);

    private static final Map<UUID, Opening> OPENINGS = new HashMap<>();
    private static final Map<PokemonEntity, Miniboss> MINIBOSSES = new IdentityHashMap<>();

    private Minibosses() {}

    static void register() {
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> {
            OPENINGS.values().removeIf(Opening::tick);
            MINIBOSSES.values().removeIf(Miniboss::tick);
            PrivateFights.set(event.getServer(), findPrivateFights());
        });
        Wormholes.onEntityLoad(Minibosses::turnBack);
        CobblemonEvents.POKEMON_CAPTURED.subscribe(Priority.NORMAL, event -> {
            setMinibossAspect(event.getPokemon(), false);
            return Unit.INSTANCE;
        });
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> {
            MINIBOSSES.clear();
            OPENINGS.clear();
        });
    }

    private static Map<UUID, PokemonEntity> findPrivateFights() {
        Map<UUID, PokemonEntity> fights = new HashMap<>();
        for (Miniboss fight : MINIBOSSES.values()) {
            Boss boss = Bosses.get(fight.entity);
            if (boss == null || boss.getDef().getMaxTrainers() > 1) continue;
            boss.getPlayers().forEach(player -> fights.put(player.getUUID(), fight.entity));
            for (Opening opening : OPENINGS.values()) {
                if (opening.boss == boss && opening.isStarting()) fights.put(opening.player.getUUID(), fight.entity);
            }
        }
        return fights;
    }

    // The fight isn't saved and minibosses go back to normal after a restart
    private static void turnBack(Entity entity, ServerLevel level) {
        if (!entity.getTags().contains(MINIBOSS_TAG) || Bosses.get(entity) != null || !(entity instanceof PokemonEntity pokemon)) return;
        pokemon.removeTag(MINIBOSS_TAG);
        PokemonProperties.Companion.parse("uncatchable=false").apply(pokemon);
        setMinibossAspect(pokemon.getPokemon(), false);
    }

    private static boolean canBeMiniboss(ServerPlayer player, PokemonEntity entity) {
        Pokemon pokemon = entity.getPokemon();
        if (entity.level().isClientSide() || !HwModes.playsProgression(player)) return false;
        if (!entity.getTags().contains(Progression.FROM_WORMHOLE) || !pokemon.isWild()) return false;
        if (!WormholePokemon.isUltraBeast(pokemon.getSpecies()) || Progression.isLeftOut(pokemon)) return false;
        UUID owner = OwnEncounters.getOwner(entity);
        return owner == null || owner.equals(player.getUUID());
    }

    private static @Nullable Boss makeMiniboss(PokemonEntity entity) {
        if (entity.getBattleId() != null || !ShowdownPool.isAvailable()) return null;
        Pokemon pokemon = entity.getPokemon();
        String beast = Progression.getBeastId(pokemon);
        BossDef def = ObjectUtils.firstNonNull(BossDefs.get(Wormholes.id("ultra_beast_" + beast)),
                BossDefs.get(Wormholes.id("ultra_beast")));
        if (def == null) return null;

        if (!entity.getTags().contains(MINIBOSS_TAG)) {
            int oldLevel = pokemon.getLevel();
            if (!def.properties.isBlank()) PokemonProperties.Companion.parse(def.properties).apply(entity);
            if (pokemon.getLevel() < oldLevel) pokemon.setLevel(oldLevel);
            pokemon.heal();
            entity.addTag(MINIBOSS_TAG);
        }
        setMinibossAspect(pokemon, true);
        PokemonProperties.Companion.parse("uncatchable").apply(entity);
        Miniboss fight = new Miniboss(entity, beast);
        MINIBOSSES.put(entity, fight);
        return Bosses.makeBoss(entity, def, "", fight);
    }

    // The client's battle camera looks for it
    private static void setMinibossAspect(Pokemon pokemon, boolean on) {
        Set<String> forced = new HashSet<>(pokemon.getForcedAspects());
        boolean changed = on ? forced.add(Progression.MINIBOSS_ASPECT) : forced.remove(Progression.MINIBOSS_ASPECT);
        if (changed) pokemon.setForcedAspects(forced);
    }

    // null lets the normal battle start. It's an error while the screen's still going black and Opening starts it after
    public static @Nullable BattleStartResult startBattle(ServerPlayer player, PokemonEntity entity, @Nullable UUID lead) {
        if (!canBeMiniboss(player, entity)) return null;
        Boss existing = Bosses.get(entity);
        Boss boss = existing != null ? existing : makeMiniboss(entity);
        if (boss == null) return null;

        Miniboss fight = MINIBOSSES.get(entity);
        boolean isOver = boss.getPhase() != Boss.Phase.FIGHT || fight != null && fight.beaten;
        if (isOver || OPENINGS.containsKey(player.getUUID()) || boss.isFighting(player)) return new ErroredBattleStart();
        int starting = (int) OPENINGS.values().stream().filter(opening -> opening.boss == boss && opening.isStarting()).count();
        if (!boss.hasRoom(starting)) return boss.refuseFull(player);
        if (!player.connection.hasChannel(OPENING)) {
            MinibossPlacement.findSeat(boss, player, entity);
            return boss.join(player, lead);
        }

        recallParty(player);
        if (boss.getDef().music != null) Boss.playMusic(player, boss.getDef().music);
        PacketDistributor.sendToPlayer(player, OPENING);
        OPENINGS.put(player.getUUID(), new Opening(player, entity, boss, lead));
        return new ErroredBattleStart();
    }

    private static void recallParty(ServerPlayer player) {
        for (Pokemon pokemon : PlayerExtensionsKt.party(player)) {
            PokemonEntity out = pokemon.getEntity();
            if (out != null && !out.isRemoved() && !out.isBattling()) out.recallWithAnimation();
        }
    }

    private static final class Miniboss implements Boss.Rules {
        final PokemonEntity entity;
        final String beast;
        final List<UUID> beatenBy = new ArrayList<>();
        boolean beaten;
        boolean catchable;
        int ticksSinceBeaten;

        Miniboss(PokemonEntity entity, String beast) {
            this.entity = entity;
            this.beast = beast;
        }

        @Override
        public boolean onDefeated(Boss boss) {
            beaten = true;
            catchable = true;
            for (ServerPlayer player : boss.getPlayers()) {
                beatenBy.add(player.getUUID());
                Progression.markBeaten(player, beast);
                catchable &= HwModes.playsProgression(player) && Progression.hasBeatenNecrozma(player) && Progression.didRideCount(player);
            }
            if (!catchable) boss.endAllAsWins();
            return !catchable;
        }

        @Override
        public boolean isSaved() {
            return false;
        }

        @Override
        public boolean resetsBoosts() {
            return true;
        }

        boolean tick() {
            Boss boss = Bosses.get(entity);
            if (entity.isRemoved() || boss == null) return true;
            if (!beaten) {
                if (entity.tickCount % KEEP_APART_INTERVAL == 0) MinibossPlacement.keepApart(entity, boss);
                return false;
            }

            ticksSinceBeaten++;
            int limit = catchable ? BossConfig.get().catchSeconds * 20 : VANISH_TICKS;
            if (ticksSinceBeaten <= limit && !boss.getBattles().isEmpty()) return false;
            boss.getBattles().forEach(PokemonBattle::stop);
            if (!catchable) playVanish();
            entity.discard();
            return true;
        }

        private void playVanish() {
            float halfWidth = entity.getBbWidth() / 2;
            float halfHeight = entity.getBbHeight() / 2;
            ((ServerLevel) entity.level()).sendParticles(ParticleTypes.PORTAL, entity.getX(), entity.getY() + halfHeight, entity.getZ(),
                    60, halfWidth, halfHeight, halfWidth, 0.4);
            for (UUID id : beatenBy) {
                ServerPlayer player = entity.getServer().getPlayerList().getPlayer(id);
                if (!HwModes.playsProgression(player)) continue;
                Progression.sendMessage(player, "ultra_beast_escaped", ChatFormatting.GRAY,
                        entity.getPokemon().getSpecies().getTranslatedName());
            }
        }
    }

    private static final class Opening {
        final ServerPlayer player;
        final PokemonEntity entity;
        final Boss boss;
        final @Nullable UUID lead;
        boolean seated;
        int ticks;

        Opening(ServerPlayer player, PokemonEntity entity, Boss boss, @Nullable UUID lead) {
            this.player = player;
            this.entity = entity;
            this.boss = boss;
            this.lead = lead;
        }

        boolean isStarting() {
            return ticks < OPENING.getBlackTick();
        }

        boolean tick() {
            boolean gone = player.isRemoved() || entity.isRemoved() || Bosses.get(entity) != boss;
            int blackTick = OPENING.getBlackTick();
            ticks++;
            if (ticks < blackTick && !gone) return false;
            if (gone || ticks == blackTick && !startBattle()) {
                if (boss.getDef().music != null && !player.isRemoved()) Boss.playMusic(player, null);
                return true;
            }

            if (seated && ticks > blackTick && ticks % FACE_INTERVAL == 0) {
                for (PokemonEntity out : Bosses.getSentOut(player)) {
                    MinibossPlacement.setYaw(out, MinibossPlacement.getYawTo(out.position(), entity.position()));
                }
            }
            return ticks >= blackTick + FACE_TICKS;
        }

        private boolean startBattle() {
            if (!canStillStart()) return false;
            recallParty(player);
            MinibossStages.Stage stage = MinibossPlacement.moveToStage(boss, player, entity, lead);
            seated = stage != null || MinibossPlacement.findSeat(boss, player, entity);
            boss.placeCamera(stage != null && hasView(stage) ? stage.camera() : null);
            return boss.join(player, lead) instanceof SuccessfulBattleStart;
        }

        private boolean canStillStart() {
            if (player.level() != entity.level() || !player.isAlive() || player.distanceTo(entity) > MAX_OPENING_DISTANCE) return false;
            return BattleRegistry.getBattleByParticipatingPlayer(player) == null && boss.getPhase() == Boss.Phase.FIGHT;
        }

        private boolean hasView(MinibossStages.Stage stage) {
            ServerLevel level = (ServerLevel) entity.level();
            Vec3 cameraPos = entity.position().add(stage.camera().position());
            if (MinibossPlacement.canCameraSee(level, cameraPos, entity.position(), stage.pokemon(), entity)) return true;
            Wormholes.LOGGER.warn("[progression] {}'s miniboss camera {} is blocked here: normal battle view",
                    level.dimension().location(), cameraPos);
            return false;
        }
    }
}
