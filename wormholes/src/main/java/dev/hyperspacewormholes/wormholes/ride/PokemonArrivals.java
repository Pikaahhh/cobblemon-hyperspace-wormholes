package dev.hyperspacewormholes.wormholes.ride;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.cobblemon.mod.common.pokemon.Pokemon;
import dev.hyperspacewormholes.wormholes.Wormholes;
import dev.hyperspacewormholes.wormholes.entity.WormholeEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** Drops a wormhole Pokemon out of its own small wormhole. */
public final class PokemonArrivals {
    private static final int PAUSE_TICKS = 40;
    private static final int OPEN_TICKS = 15;
    private static final int DESCENT_TICKS = 50;
    private static final int LINGER_TICKS = 10;
    static final int TICKS_UNTIL_CLOSED = PAUSE_TICKS + OPEN_TICKS + DESCENT_TICKS + LINGER_TICKS + WormholeEntity.CLOSE_TICKS;
    private static final double MAX_DROP = 7;
    private static final double MOUTH_GAP = 0.4;
    private static final float FACING_DOWN = 90f;
    private static final int PORTAL_HALF_WIDTH = 3;
    private static final int PORTAL_DEPTH = 4;

    private static final class Emergence {
        final ServerLevel level;
        final PokemonEntity entity;
        final Vec3 landing;
        final float yaw;
        final WormholeType type;
        final boolean rainbow;
        Vec3 from;
        boolean noGravityBefore;
        boolean noAiBefore;
        int age;

        Emergence(ServerLevel level, PokemonEntity entity, Vec3 landing, float yaw, WormholeType type, boolean rainbow) {
            this.level = level;
            this.entity = entity;
            this.landing = landing;
            this.yaw = yaw;
            this.type = type;
            this.rainbow = rainbow;
        }
    }

    private static final List<Emergence> ACTIVE = new ArrayList<>();

    private PokemonArrivals() {}

    static void start(ServerLevel level, PokemonEntity entity, Vec3 landing, float yaw, WormholeType type, boolean rainbow) {
        entity.setPos(landing);
        ACTIVE.add(new Emergence(level, entity, landing, yaw, type, rainbow));
    }

    public static void tick(MinecraftServer server) {
        for (Iterator<Emergence> it = ACTIVE.iterator(); it.hasNext(); ) {
            Emergence arrival = it.next();
            arrival.age++;
            if (arrival.age < PAUSE_TICKS) continue;
            if (arrival.age == PAUSE_TICKS) {
                open(arrival);
                continue;
            }
            int sinceOpened = arrival.age - PAUSE_TICKS;
            if (sinceOpened < OPEN_TICKS) continue;
            if (sinceOpened == OPEN_TICKS) {
                arrival.entity.moveTo(arrival.from.x, arrival.from.y, arrival.from.z, arrival.yaw, 0f);
                arrival.noGravityBefore = arrival.entity.isNoGravity();
                arrival.noAiBefore = arrival.entity.isNoAi();
                arrival.entity.setNoGravity(true);
                arrival.entity.setNoAi(true);
                arrival.level.addFreshEntity(arrival.entity);
                OwnEncounters.runForOwner(arrival.entity, () -> {
                    arrival.level.playSound(null, arrival.from.x, arrival.from.y, arrival.from.z, SoundEvents.PORTAL_TRAVEL,
                            SoundSource.NEUTRAL, 0.3f, 1.8f);
                    if (arrival.type == WormholeType.GOLD || arrival.type == WormholeType.WHITE) announce(arrival);
                });
                continue;
            }
            if (arrival.entity.isRemoved() || arrival.entity.level() != arrival.level) {
                it.remove();
                continue;
            }
            float t = Math.min(1f, (sinceOpened - OPEN_TICKS) / (float) DESCENT_TICKS);
            float eased = 1 - (1 - t) * (1 - t);
            arrival.entity.setPos(arrival.from.lerp(arrival.landing, eased));
            arrival.entity.setDeltaMovement(Vec3.ZERO);
            arrival.entity.setYRot(arrival.yaw);
            arrival.entity.setYBodyRot(arrival.yaw);
            arrival.entity.fallDistance = 0;
            if (t >= 1) {
                arrival.entity.setNoGravity(arrival.noGravityBefore);
                arrival.entity.setNoAi(arrival.noAiBefore);
                it.remove();
            }
        }
    }

    private static void open(Emergence arrival) {
        double drop = 0;
        for (double d = 0.5; d <= MAX_DROP; d += 0.5) {
            arrival.entity.setPos(arrival.landing.add(0, d, 0));
            if (!arrival.level.noCollision(arrival.entity)) break;
            drop = d;
        }
        arrival.entity.setPos(arrival.landing);
        double height = arrival.entity.getBbHeight() + MOUTH_GAP;
        while (drop > 0 && !portalClear(arrival.level, arrival.landing.add(0, drop + height, 0))) drop -= 0.5;
        drop = Math.max(0, drop);
        Vec3 mouth = arrival.landing.add(0, drop + height, 0);
        if (!portalClear(arrival.level, mouth)) clearPortal(arrival.level, mouth);
        arrival.from = arrival.landing.add(0, drop, 0);

        WormholeEntity portal = Wormholes.WORMHOLE.create(arrival.level);
        portal.setDecorative(true);
        portal.setWormholeType(arrival.type);
        portal.setRainbow(arrival.rainbow);
        portal.setLifetime(OPEN_TICKS + DESCENT_TICKS + LINGER_TICKS + WormholeEntity.CLOSE_TICKS);
        double mouthY = arrival.from.y + arrival.entity.getBbHeight() + MOUTH_GAP;
        portal.moveTo(arrival.from.x, mouthY - WormholeEntity.SIZE / 2, arrival.from.z, arrival.yaw, FACING_DOWN);
        OwnEncounters.share(portal, arrival.entity);
        arrival.level.addFreshEntity(portal);
        OwnEncounters.runForOwner(arrival.entity, () ->
                WormholeSounds.open(arrival.level, new Vec3(arrival.from.x, mouthY, arrival.from.z), 0.5f, 1.9f));
    }

    private static void announce(Emergence arrival) {
        Pokemon pokemon = arrival.entity.getPokemon();
        arrival.level.playSound(null, arrival.from.x, arrival.from.y, arrival.from.z,
                SoundEvent.createVariableRangeEvent(LegendRoar.cryId(pokemon)), SoundSource.NEUTRAL, 3f, 1f);
    }

    static boolean portalClear(ServerLevel level, Vec3 mouth) {
        for (BlockPos pos : portalBlocks(mouth)) {
            BlockState state = level.getBlockState(pos);
            if (!state.getCollisionShape(level, pos).isEmpty()) return false;
            if (!state.getFluidState().isEmpty() && !UltraWarpRules.isUnderwater(level)) return false;
        }
        return true;
    }

    private static void clearPortal(ServerLevel level, Vec3 mouth) {
        for (BlockPos pos : portalBlocks(mouth)) {
            if (LandingClearing.isClearableGrowth(level.getBlockState(pos))) {
                level.setBlockAndUpdate(pos, LandingClearing.emptyBlock(level));
            }
        }
    }

    private static Iterable<BlockPos> portalBlocks(Vec3 mouth) {
        BlockPos centre = BlockPos.containing(mouth);
        return BlockPos.betweenClosed(centre.offset(-PORTAL_HALF_WIDTH, 0, -PORTAL_HALF_WIDTH),
                centre.offset(PORTAL_HALF_WIDTH, PORTAL_DEPTH, PORTAL_HALF_WIDTH));
    }

    public static void finishAll() {
        for (Emergence arrival : ACTIVE) {
            if (arrival.age - PAUSE_TICKS < OPEN_TICKS) {
                arrival.entity.moveTo(arrival.landing.x, arrival.landing.y, arrival.landing.z, arrival.yaw, 0f);
                arrival.level.addFreshEntity(arrival.entity);
            } else if (!arrival.entity.isRemoved()) {
                arrival.entity.setPos(arrival.landing);
                arrival.entity.setNoGravity(arrival.noGravityBefore);
                arrival.entity.setNoAi(arrival.noAiBefore);
            }
        }
        ACTIVE.clear();
    }
}
