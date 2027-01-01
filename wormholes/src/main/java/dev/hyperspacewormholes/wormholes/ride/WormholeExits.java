package dev.hyperspacewormholes.wormholes.ride;

import dev.hyperspacewormholes.wormholes.Wormholes;
import dev.hyperspacewormholes.wormholes.entity.WormholeEntity;
import dev.hyperspacewormholes.wormholes.ride.WormholeDestinations.*;
import dev.hyperspacewormholes.wormholes.world.Zone;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

final class WormholeExits {
    static final float EXIT_RADIUS = 3.1f;
    static final double EXIT_AIM_HEIGHT = 1.5;
    private static final float GAME_LARGEST_EXIT = 3.82f;
    private static final double SAME_SPOT = 1.0;

    private static final int[] BEHIND = {12, 10, 14, 8, 16, 18};
    private static final int[] BESIDE = {0, 4, -4, 8, -8};
    private static final int MAX_CLIMB = 24;
    private static final int CLEAR_HALF_WIDTH = 2;
    private static final int CLEAR_HEIGHT = 6;

    private static final List<WormholeEntity> OPEN_WORMHOLES = new ArrayList<>();

    static WormholeEntity openReturnWormhole(Arrival arrival, HomePoint home, WormholeKind type, ServerPlayer owner) {
        List<ServerPlayer> passengers = UltraWarpRide.getPassengers(owner);
        WormholeEntity wormhole = openBehind(arrival, type, 0, false);
        WaysHome.track(wormhole, home, owner, passengers, UltraBeastWorlds.isHome(arrival.level()));
        if (type instanceof CustomWormhole && !type.leadsToStructures()) CustomWormholes.onArrived(owner, passengers);
        return wormhole;
    }

    static void openWayHomeBeside(ServerPlayer player, HomePoint home) {
        Arrival arrival = WormholeDestinations.createArrival(player.serverLevel(), player.position(), player.getYRot());
        openReturnWormhole(arrival, home, WormholeType.WHITE, player);
    }

    static WormholeEntity openBehind(Arrival arrival, WormholeKind type, int lifetimeTicks, boolean decorative) {
        ServerLevel level = arrival.level();
        Zone.Exit exit = null;
        if (UltraZones.isZone(level)) exit = UltraZones.getZone(level).getNearest(arrival.pos().x, arrival.pos().z).exit();
        if (exit != null) return openAtExit(level, exit, type, lifetimeTicks, decorative);

        Vec3 pos = Vec3.atBottomCenterOf(findRoomBehind(arrival));
        Vec3 target = arrival.pos().add(0, EXIT_AIM_HEIGHT, 0);
        float yaw = arrival.yaw();
        if (target.subtract(pos).horizontalDistance() >= 1) yaw = WildsShadows.getYawTo(pos, target);

        float scale = 1;
        if (UltraBeastWorlds.isHome(level)) {
            pos = pos.add(0, EXIT_RADIUS - WormholeEntity.SIZE / 2, 0);
            scale = EXIT_RADIUS / WormholeEntity.RIM;
        }
        return openWormhole(level, pos, yaw, RiderArrival.EXIT_PITCH, scale, type, lifetimeTicks, decorative);
    }

    private static WormholeEntity openAtExit(ServerLevel level, Zone.Exit exit, WormholeKind type, int lifetimeTicks,
                                             boolean decorative) {
        float radius = EXIT_RADIUS;
        if (!UltraBeastWorlds.isHome(level)) radius = Math.min(exit.radius(), EXIT_RADIUS);
        Vec3 centre = exit.centre();
        double bottom = centre.y - exit.radius();
        if (exit.radius() > GAME_LARGEST_EXIT) bottom = LandingGround.findBelow(level, centre).y;
        Vec3 pos = new Vec3(centre.x, bottom + radius - WormholeEntity.SIZE / 2, centre.z);
        return openWormhole(level, pos, exit.yaw(), exit.pitch(), radius / WormholeEntity.RIM, type, lifetimeTicks, decorative);
    }

    private static BlockPos findRoomBehind(Arrival arrival) {
        ServerLevel level = arrival.level();
        BlockPos feet = BlockPos.containing(arrival.pos());
        BlockPos ground = findGroundBehind(level, arrival.plan(), feet);
        BlockPos base = findRoomAbove(level, ground);
        int lowest = Math.min(ground.getY(), feet.getY()) - LandingGround.MAX_HEIGHT_GAP;
        while (base.getY() - 1 >= lowest && hasRoom(level, base.below())) base = base.below();
        return base;
    }

    private static BlockPos findGroundBehind(ServerLevel level, Plan plan, BlockPos feet) {
        for (int back : BEHIND) {
            for (int side : BESIDE) {
                BlockPos ground = LandingGround.findNear(level, plan.offset(feet, -back, side));
                if (ground != null) return ground;
            }
        }
        return plan.offset(feet, -BEHIND[0], 0);
    }

    private static BlockPos findRoomAbove(ServerLevel level, BlockPos ground) {
        for (int up = 0; up <= MAX_CLIMB; up++) {
            if (hasRoom(level, ground.above(up))) return ground.above(up);
        }
        return ground;
    }

    private static boolean hasRoom(ServerLevel level, BlockPos base) {
        BlockPos from = base.offset(-CLEAR_HALF_WIDTH, 0, -CLEAR_HALF_WIDTH);
        BlockPos to = base.offset(CLEAR_HALF_WIDTH, CLEAR_HEIGHT - 1, CLEAR_HALF_WIDTH);
        return BlockPos.betweenClosedStream(from, to).noneMatch(pos -> LandingGround.isBlocked(level, pos));
    }

    // A lifetime of 0 never runs out
    static WormholeEntity openWormhole(ServerLevel level, Vec3 pos, float yaw, float pitch, float scale,
                                       WormholeKind type, int lifetimeTicks, boolean decorative) {
        OPEN_WORMHOLES.removeIf(Entity::isRemoved);
        for (WormholeEntity open : OPEN_WORMHOLES) {
            if (open.level() != level || open.isClosing()) continue;
            if (open.position().distanceToSqr(pos) > SAME_SPOT * SAME_SPOT) continue;
            if (!decorative) open.setDecorative(false);
            int lifetime = open.getLifetime();
            if (lifetime > 0) open.setLifetime(lifetimeTicks <= 0 ? 0 : Math.max(lifetime, open.tickCount + lifetimeTicks));
            return open;
        }

        WormholeEntity wormhole = Wormholes.WORMHOLE.get().create(level);
        wormhole.setDecorative(decorative);
        wormhole.setKind(type);
        wormhole.setLifetime(lifetimeTicks);
        wormhole.setScale(scale);
        wormhole.moveTo(pos.x, pos.y, pos.z, yaw, pitch);
        level.addFreshEntity(wormhole);
        OPEN_WORMHOLES.add(wormhole);
        WormholeSounds.playOpen(level, pos.add(0, WormholeEntity.SIZE / 2, 0), 0.6f, 1.7f);
        return wormhole;
    }

    static void onStopped() {
        OPEN_WORMHOLES.clear();
    }
}
