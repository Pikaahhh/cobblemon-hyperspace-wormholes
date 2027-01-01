package dev.hyperspacewormholes.hyperspace;

import com.cobblemon.mod.common.api.moves.*;
import com.cobblemon.mod.common.api.moves.categories.DamageCategories;
import com.cobblemon.mod.common.api.types.ElementalType;
import com.cobblemon.mod.common.battles.BattleRegistry;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.cobblemon.mod.common.net.messages.client.animation.PlayPosableAnimationPacket;
import com.cobblemon.mod.common.pokemon.Pokemon;
import dev.hyperspacewormholes.hyperspace.QuickBattlePackets.*;
import dev.hyperspacewormholes.wormholes.ride.*;
import java.util.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.fabricmc.fabric.api.networking.v1.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.*;
import org.jetbrains.annotations.Nullable;

public class QuickBattles {
    public static final String FIT_PATH = "hyperspace_wormholes_fit_path";
    private static final int GIVE_UP_TICKS = 200;
    private static final double TARGET_RANGE = 10;
    private static final double SEND_OUT_RANGE = 48;
    private static final int DEFAULT_PHYSICAL_TICKS = 8, DEFAULT_SPECIAL_TICKS = 12;
    private static final int MAX_CONTACT_TICKS = 100;
    private static final Set<String> RETALIATION_MOVES = Set.of("counter", "mirrorcoat", "metalburst", "comeuppance", "shelltrap", "bide");
    private static final Set<String> PROTECTED_LABELS = Set.of("legendary", "mythical", "ultra_beast", "paradox");

    private static final Map<PokemonEntity, Attack> attacks = new HashMap<>();
    private static final Map<String, Long> cooldowns = new HashMap<>();

    private static class Attack {
        final UUID owner;
        final Entity target;
        // Only set for monitors. The target is an invisible marker inside it then
        final @Nullable BlockPos monitor;
        final Move move;
        final boolean physical;
        final MoveTimeline timeline;
        final int contactTicks;
        final QuickBattleChase chase;
        boolean timelinePlayed, isOver;
        int age;
        int startedAt = -1;

        Attack(UUID owner, Entity target, @Nullable BlockPos monitor, Move move, int clientTicks, QuickBattleChase chase) {
            this.owner = owner;
            this.target = target;
            this.monitor = monitor;
            this.move = move;
            this.physical = isPhysical(move.getTemplate());
            this.chase = chase;
            this.timeline = MoveTimeline.of(move.getName());
            int ticks = timeline.getContactTicks();
            if (ticks <= 0) ticks = clientTicks;
            if (ticks <= 0) ticks = physical ? DEFAULT_PHYSICAL_TICKS : DEFAULT_SPECIAL_TICKS;
            this.contactTicks = Math.min(ticks, MAX_CONTACT_TICKS);
        }

        void removeMarker() {
            if (monitor != null) target.discard();
        }
    }

    public static void register() {
        PayloadTypeRegistry.playC2S().register(BallAttack.TYPE, BallAttack.CODEC);
        PayloadTypeRegistry.playC2S().register(MonitorAttack.TYPE, MonitorAttack.CODEC);
        PayloadTypeRegistry.playC2S().register(Aim.TYPE, Aim.CODEC);
        PayloadTypeRegistry.playS2C().register(MoveList.TYPE, MoveList.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(BallAttack.TYPE, (packet, context) -> attackEntity(context.player(), packet));
        ServerPlayNetworking.registerGlobalReceiver(MonitorAttack.TYPE, (packet, context) -> attackMonitor(context.player(), packet));
        ServerPlayNetworking.registerGlobalReceiver(Aim.TYPE, (packet, context) -> sendMoves(context.player(), packet.pokemon()));
        ServerTickEvents.END_SERVER_TICK.register(QuickBattles::tick);
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            attacks.values().forEach(Attack::removeMarker);
            attacks.clear();
            cooldowns.clear();
        });
    }

    public static boolean wild(Entity entity) {
        if (!(entity instanceof PokemonEntity pokemon)) return false;
        if (!pokemon.isAlive() || pokemon.getOwnerUUID() != null || pokemon.isBattling()) return false;
        Pokemon wild = pokemon.getPokemon();
        return !wild.isFainted() && !wild.getShiny() && Collections.disjoint(wild.getSpecies().getLabels(), PROTECTED_LABELS);
    }

    static boolean isPhysical(MoveTemplate move) {
        return move.getDamageCategory() == DamageCategories.INSTANCE.getPHYSICAL();
    }

    public static boolean canUseQuickly(MoveTemplate move) {
        return move.getDamageCategory() != DamageCategories.INSTANCE.getSTATUS() && !RETALIATION_MOVES.contains(move.getName());
    }

    public static int getCooldown(MoveTemplate move) {
        return (int) Math.round(20 * (1 + move.getPower() / 10));
    }

    public static @Nullable PokemonEntity findSentOut(Player player, Optional<UUID> selectedId) {
        AABB area = player.getBoundingBox().inflate(SEND_OUT_RANGE);
        List<PokemonEntity> out = player.level().getEntitiesOfClass(PokemonEntity.class, area, entity ->
                entity.isAlive() && !entity.isBattling() && !entity.isVehicle() && player.getUUID().equals(entity.getOwnerUUID()));
        for (PokemonEntity entity : out) {
            if (selectedId.equals(Optional.of(entity.getPokemon().getUuid()))) return entity;
        }
        return out.stream().min(Comparator.comparingDouble(player::distanceToSqr)).orElse(null);
    }

    private static void sendMoves(ServerPlayer player, Optional<UUID> selectedId) {
        PokemonEntity pokemon = findSentOut(player, selectedId);
        List<MoveInfo> moves = new ArrayList<>();
        if (pokemon != null) {
            for (Move move : pokemon.getPokemon().getMoveSet().getMoves()) {
                int cooldown = getCooldown(player.server, pokemon, move);
                moves.add(new MoveInfo(move.getName(), move.getCurrentPp(), move.getMaxPp(), cooldown));
            }
        }
        ServerPlayNetworking.send(player, new MoveList(moves, attacks.containsKey(pokemon)));
    }

    private static void attackEntity(ServerPlayer player, BallAttack packet) {
        Entity target = player.level().getEntity(packet.targetId());
        if (target == null || !target.isAlive() || target.distanceTo(player) > TARGET_RANGE || !target.broadcastToPlayer(player)) return;
        if (!(target instanceof FloatingBall ball && ball.belongsTo(player) || wild(target))) return;
        PokemonEntity pokemon = findSentOut(player, packet.pokemon());
        if (!canUseMove(player, pokemon, packet.slot())) return;
        begin(player, pokemon, getMove(pokemon, packet.slot()), target, null, packet.contactTicks(), packet.canRun(), packet.pokemon());
    }

    private static void attackMonitor(ServerPlayer player, MonitorAttack packet) {
        ServerLevel level = player.serverLevel();
        BlockPos monitorPos = packet.pos();
        Vec3 centre = Vec3.atCenterOf(monitorPos);
        if (!ItemAnalyser.isMonitor(level.getBlockState(monitorPos)) || !ItemAnalyser.canBreak(level, monitorPos)) return;
        if (centre.distanceTo(player.getEyePosition()) > TARGET_RANGE) return;
        PokemonEntity pokemon = findSentOut(player, packet.pokemon());
        if (!canUseMove(player, pokemon, packet.slot())) return;

        Entity marker = EntityType.ITEM_DISPLAY.create(level);
        marker.setPos(centre);
        level.addFreshEntity(marker);
        begin(player, pokemon, getMove(pokemon, packet.slot()), marker, monitorPos, packet.contactTicks(), packet.canRun(),
                packet.pokemon());
    }

    private static Move getMove(PokemonEntity pokemon, int slot) {
        return pokemon.getPokemon().getMoveSet().getMoves().get(slot);
    }

    private static boolean canUseMove(ServerPlayer player, PokemonEntity pokemon, int slot) {
        if (pokemon == null || attacks.containsKey(pokemon)) return false;
        if (BattleRegistry.getBattleByParticipatingPlayer(player) != null) return false;
        if (slot < 0 || slot >= pokemon.getPokemon().getMoveSet().getMoves().size()) return false;
        Move move = getMove(pokemon, slot);
        return canUseQuickly(move.getTemplate()) && move.getCurrentPp() > 0 && getCooldown(player.server, pokemon, move) <= 0;
    }

    private static void begin(ServerPlayer player, PokemonEntity pokemon, Move move, Entity target, @Nullable BlockPos monitor,
                              int contactTicks, boolean canRun, Optional<UUID> selectedId) {
        move.setCurrentPp(move.getCurrentPp() - 1);
        cooldowns.put(getCooldownKey(pokemon, move), (long) player.server.getTickCount() + getCooldown(move.getTemplate()));
        attacks.put(pokemon, new Attack(player.getUUID(), target, monitor, move, contactTicks,
                new QuickBattleChase(pokemon, target, canRun)));
        sendMoves(player, selectedId);
    }

    private static String getCooldownKey(PokemonEntity pokemon, Move move) {
        return pokemon.getPokemon().getUuid() + " " + move.getName();
    }

    private static int getCooldown(MinecraftServer server, PokemonEntity pokemon, Move move) {
        return (int) Math.max(0, cooldowns.getOrDefault(getCooldownKey(pokemon, move), 0L) - server.getTickCount());
    }

    private static void tick(MinecraftServer server) {
        MoveTimeline.playParticles(server);
        for (PokemonEntity pokemon : List.copyOf(attacks.keySet())) {
            Attack attack = attacks.get(pokemon);
            OwnEncounters.runForViewerOf(attack.target, () -> attack.isOver = tickAttack(server, pokemon, attack));
            if (!attack.isOver) continue;
            attacks.remove(pokemon);
            finish(server, pokemon, attack);
        }
    }

    private static boolean tickAttack(MinecraftServer server, PokemonEntity pokemon, Attack attack) {
        if (!pokemon.isAlive() || pokemon.isRemoved() || !canStillHit(pokemon, attack)) return true;
        attack.age++;
        pokemon.getLookControl().setLookAt(attack.target);
        if (pokemon.isVehicle() || attack.startedAt < 0 && attack.age > GIVE_UP_TICKS) {
            callOff(pokemon, attack);
            return true;
        }
        if (attack.startedAt >= 0) {
            if (attack.age - attack.startedAt < attack.contactTicks) return false;
            hit(server, pokemon, attack);
            return true;
        }
        if (!attack.physical || attack.chase.isInReach()) {
            pokemon.setSprinting(false);
            start(server, pokemon, attack);
        } else {
            attack.chase.tick(attack.age);
        }
        return false;
    }

    private static boolean canStillHit(PokemonEntity pokemon, Attack attack) {
        Entity target = attack.target;
        if (!target.isAlive() || pokemon.level() != target.level()) return false;
        if (target instanceof FloatingBall || wild(target)) return true;
        return attack.monitor != null && ItemAnalyser.isMonitor(target.level().getBlockState(attack.monitor));
    }

    private static void callOff(PokemonEntity pokemon, Attack attack) {
        attack.move.setCurrentPp(Math.min(attack.move.getMaxPp(), attack.move.getCurrentPp() + 1));
        cooldowns.remove(getCooldownKey(pokemon, attack.move));
        attack.chase.stop();
    }

    private static void finish(MinecraftServer server, PokemonEntity pokemon, Attack attack) {
        attack.chase.cleanUp();
        attack.removeMarker();
        ServerPlayer owner = server.getPlayerList().getPlayer(attack.owner);
        if (owner != null) sendMoves(owner, Optional.of(pokemon.getPokemon().getUuid()));
    }

    private static void start(MinecraftServer server, PokemonEntity pokemon, Attack attack) {
        ServerLevel level = (ServerLevel) pokemon.level();
        attack.startedAt = attack.age;
        attack.chase.stop();
        attack.timelinePlayed = attack.timeline.run(pokemon, attack.target);
        if (attack.timelinePlayed && attack.monitor != null) attack.timeline.queueParticles(level, Vec3.atCenterOf(attack.monitor));
        if (!attack.timelinePlayed) {
            Set<String> animations = new LinkedHashSet<>(MoveTimeline.getAnimations(attack.move.getName(), attack.physical));
            new PlayPosableAnimationPacket(pokemon.getId(), animations, List.of())
                    .sendToPlayers(PlayerLookup.tracking(pokemon));
            MoveSounds.playUse(level, pokemon.position(), attack.move);
        }

        ServerPlayer owner = server.getPlayerList().getPlayer(attack.owner);
        if (owner == null) return;
        owner.displayClientMessage(Component.empty().append(pokemon.getDisplayName()).append(" used ")
                .append(attack.move.getDisplayName()).append("!"), true);
    }

    private static void hit(MinecraftServer server, PokemonEntity pokemon, Attack attack) {
        ServerLevel level = (ServerLevel) pokemon.level();
        ServerPlayer owner = server.getPlayerList().getPlayer(attack.owner);
        Vec3 centre = attack.target.getBoundingBox().getCenter();
        ElementalType type = attack.move.getType();
        if (!attack.physical && !attack.timelinePlayed) drawBeam(level, pokemon.getEyePosition(), centre, type);

        // Cobblemon already plays its sound if there was a timeline, but only when a Pokemon gets hit
        if (!attack.timelinePlayed || !(attack.target instanceof PokemonEntity)) MoveSounds.playHit(level, centre, attack.move);

        if (attack.monitor != null) {
            level.sendParticles(ParticleTypes.CRIT, centre.x, centre.y, centre.z, 12, 0.3, 0.3, 0.3, 0.3);
            ItemAnalyser.onHitByMove(level, attack.monitor, type.getName().equalsIgnoreCase("electric"), attack.move.getTemplate().getPower());
        } else if (attack.target instanceof FloatingBall ball) {
            if (owner != null) {
                Tasks.addProgress(owner, Tasks.Kind.BALLS);
                Money.give(owner, ball.getMoney(owner));
            }
            ball.pop(level, owner);
        } else if (attack.target instanceof PokemonEntity wild) {
            QuickBattleDamage.hitWild(owner, pokemon, wild, attack.move);
        }
    }

    private static void drawBeam(ServerLevel level, Vec3 from, Vec3 to, ElementalType type) {
        DustParticleOptions dust = new DustParticleOptions(Vec3.fromRGB24(type.getHue()).toVector3f(), 1.2f);
        int steps = (int) Math.ceil(from.distanceTo(to) * 3);
        for (int i = 0; i <= steps; i++) {
            Vec3 point = from.lerp(to, i / (double) steps);
            level.sendParticles(dust, point.x, point.y, point.z, 1, 0.05, 0.05, 0.05, 0);
        }
    }
}
