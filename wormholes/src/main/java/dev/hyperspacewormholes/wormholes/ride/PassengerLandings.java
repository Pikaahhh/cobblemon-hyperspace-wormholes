package dev.hyperspacewormholes.wormholes.ride;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import dev.hyperspacewormholes.wormholes.Wormholes;
import dev.hyperspacewormholes.wormholes.entity.WormholeEntity;
import dev.hyperspacewormholes.wormholes.world.Zone;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.server.level.*;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.Shapes;
import org.jetbrains.annotations.Nullable;

final class PassengerLandings {
    private static final int SEARCH_RADIUS = 18;
    private static final double MIN_POKEMON_DISTANCE = 18;
    private static final double MAX_STEP = 1.01;
    private static final double WORMHOLE_SEARCH_RANGE = 40;
    private static final double WIDTH = 0.6;
    private static final double HEIGHT = 1.8;
    private static final double[] WORMHOLE_GAPS = {8, 7, 6, 5, 4};
    private static final double[] ZONE_WORMHOLE_GAPS = {2, 1.5, 1};
    private static final double[] PLAYER_GAPS = {2, 1.5, 1};

    private record Cell(int dx, int dz, Vec3 pos, boolean isEdge) {}

    private record Hole(Vec3 centre, Vec3 direction, boolean oneSided, double radius) {
        static Hole of(WormholeEntity wormhole, Vec3 arrival) {
            float yaw = wormhole.getYRot() * Mth.DEG_TO_RAD;
            float pitch = wormhole.getXRot() * Mth.DEG_TO_RAD;
            Vec3 direction = new Vec3(-Mth.sin(yaw) * Mth.cos(pitch), -Mth.sin(pitch), Mth.cos(yaw) * Mth.cos(pitch));
            boolean isAhead = arrival.add(0, HEIGHT / 2, 0).subtract(wormhole.getCenter()).dot(direction) > 0;
            return new Hole(wormhole.getCenter(), direction, isAhead, WormholeEntity.RIM * 0.8 * wormhole.getScale());
        }

        double getDistance(Vec3 pos) {
            Vec3 offset = pos.add(0, HEIGHT / 2, 0).subtract(centre);
            if (!oneSided) return Math.max(0, offset.length() - radius);
            double along = offset.dot(direction);
            if (along <= 0) return -1;
            return Math.hypot(along, Math.max(0, offset.subtract(direction.scale(along)).length() - radius));
        }
    }

    static boolean isAtZoneArrival(ServerLevel level, Vec3 pos) {
        if (!UltraZones.isZone(level)) return false;
        BlockPos arrival = UltraZones.getZone(level).getNearest(pos.x, pos.z).arrival();
        return Vec3.atBottomCenterOf(arrival).distanceToSqr(pos) < 0.01;
    }

    static List<Vec3> findLandings(ServerLevel level, Vec3 arrival, float yaw, int count, Collection<ServerPlayer> group,
                                   @Nullable WormholeEntity exit, boolean keepPos) {
        level.getChunk(BlockPos.containing(arrival));
        Vec3 floor = findStandingPos(level, arrival.x, arrival.y, arrival.z);
        Vec3 start = floor != null ? floor : arrival;
        List<Hole> holes = findHoles(level, start, exit);
        List<Vec3> taken = new ArrayList<>();
        for (ServerPlayer player : level.players()) {
            if (!player.isSpectator() && player.isAlive() && !group.contains(player)) taken.add(player.position());
        }
        List<Cell> cells = findCells(level, start, floor != null);
        Vec3 ahead = new Vec3(-Mth.sin(yaw * Mth.DEG_TO_RAD), 0, Mth.cos(yaw * Mth.DEG_TO_RAD));
        boolean zoneArrival = isAtZoneArrival(level, arrival);
        double[] wormholeGaps = zoneArrival ? ZONE_WORMHOLE_GAPS : WORMHOLE_GAPS;

        List<Vec3> spots = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            Vec3 pos;
            if (i > 0) {
                Vec3 rider = spots.getFirst();
                double exitDistance = exit != null ? getWormholeDistance(holes, rider) - 0.01 : 0;
                pos = pickSpot(cells, holes, taken, rider, ahead, exitDistance, wormholeGaps).orElse(start);
            } else if (keepPos) {
                pos = arrival;
            } else if (zoneArrival && getNearestTakenDistance(taken, start) >= 1) {
                pos = start;
            } else {
                pos = pickSpot(cells, holes, taken, start, ahead, 0, wormholeGaps).orElse(start);
            }
            spots.add(pos);
            taken.add(pos);
        }
        return spots;
    }

    private static List<Hole> findHoles(ServerLevel level, Vec3 start, @Nullable WormholeEntity exit) {
        AABB around = new AABB(start, start).inflate(WORMHOLE_SEARCH_RANGE);
        Set<WormholeEntity> wormholes =
                new HashSet<>(level.getEntitiesOfClass(WormholeEntity.class, around, wormhole -> !wormhole.isClosing()));
        if (exit != null) wormholes.add(exit);
        return wormholes.stream().map(wormhole -> Hole.of(wormhole, start)).toList();
    }

    private static Optional<Vec3> pickSpot(List<Cell> cells, List<Hole> holes, List<Vec3> taken, Vec3 goal, Vec3 ahead,
                                           double exitDistance, double[] wormholeGaps) {
        Comparator<Vec3> cost = Comparator.comparingDouble(pos ->
                pos.distanceTo(goal) + 0.5 * Math.max(0, pos.subtract(goal).dot(ahead)));
        for (boolean allowEdges : new boolean[]{false, true}) {
            for (double minDistance : new double[]{exitDistance, 0}) {
                for (double playerGap : PLAYER_GAPS) {
                    for (double wormholeGap : wormholeGaps) {
                        Optional<Vec3> best = cells.stream().filter(cell -> allowEdges || !cell.isEdge).map(Cell::pos)
                                .filter(pos -> getWormholeDistance(holes, pos) >= Math.max(minDistance, wormholeGap))
                                .filter(pos -> getNearestTakenDistance(taken, pos) >= playerGap)
                                .min(cost);
                        if (best.isPresent()) return best;
                    }
                }
            }
        }

        return cells.stream().map(Cell::pos).filter(pos -> getNearestTakenDistance(taken, pos) > 0)
                .max(Comparator.comparingDouble(pos ->
                        Math.min(getWormholeDistance(holes, pos), 4 * getNearestTakenDistance(taken, pos))));
    }

    private static double getWormholeDistance(List<Hole> holes, Vec3 pos) {
        return holes.stream().mapToDouble(hole -> hole.getDistance(pos)).min().orElse(Double.MAX_VALUE);
    }

    private static double getNearestTakenDistance(List<Vec3> taken, Vec3 pos) {
        return taken.stream().filter(other -> Math.abs(other.y - pos.y) < 3)
                .mapToDouble(other -> Math.hypot(other.x - pos.x, other.z - pos.z)).min().orElse(Double.MAX_VALUE);
    }

    // Walks out from the start block by block, so every spot can be reached on foot. Without a floor
    // (in the air or deep water) it only needs room
    private static List<Cell> findCells(ServerLevel level, Vec3 start, boolean hasFloor) {
        Zone zone = UltraZones.getZone(level);
        if (zone != null) zone = zone.getNearest(start.x, start.z);
        boolean walled = zone != null && zone.isAllowedAt(start.x, start.y, start.z);
        Vec3 pokemonPos = zone != null && zone.spot() != null ? zone.getStandingPos(zone.spot()) : start;
        double pokemonDistance = Math.min(MIN_POKEMON_DISTANCE, start.distanceTo(pokemonPos)) - 0.01;
        double depth = getFluidDepth(level, start);

        Set<Long> seen = new HashSet<>(Set.of(0L));
        Deque<Cell> queue = new ArrayDeque<>(List.of(new Cell(0, 0, start, false)));
        List<Cell> cells = new ArrayList<>();
        while (!queue.isEmpty()) {
            Cell cell = queue.poll();
            boolean isEdge = false;
            for (Direction side : Direction.Plane.HORIZONTAL) {
                int dx = cell.dx + side.getStepX();
                int dz = cell.dz + side.getStepZ();
                Vec3 sidePos = new Vec3(start.x + dx, cell.pos.y, start.z + dz);
                Vec3 pos = findSpot(level, sidePos, hasFloor);
                if (pos == null) {
                    if (hasFloor && hasRoom(level, sidePos)) isEdge = true;
                    continue;
                }
                if (dx * dx + dz * dz > SEARCH_RADIUS * SEARCH_RADIUS || !seen.add(ChunkPos.asLong(dx, dz))) continue;
                boolean isWalledOff = walled && !canWalkTo(level, zone, cell.pos, pos);
                if (!isWalledOff && !isHazardous(level, pos) && getFluidDepth(level, pos) <= depth + 0.05) {
                    queue.add(new Cell(dx, dz, pos, false));
                }
            }
            boolean canStand = hasFloor || hasRoom(level, cell.pos);
            if (!canStand || isNearPokemon(level, cell.pos) || cell.pos.distanceTo(pokemonPos) < pokemonDistance) continue;
            cells.add(new Cell(cell.dx, cell.dz, cell.pos, isEdge));
        }
        return cells;
    }

    private static @Nullable Vec3 findSpot(ServerLevel level, Vec3 pos, boolean needsFloor) {
        level.getChunk(BlockPos.containing(pos));
        if (needsFloor) return findStandingPos(level, pos.x, pos.y, pos.z);
        return hasRoom(level, pos) ? pos : null;
    }

    private static boolean canWalkTo(ServerLevel level, Zone zone, Vec3 from, Vec3 to) {
        if (!zone.isAllowedAt(to.x, to.y, to.z) || zone.hasCrossedWall(from, to, HEIGHT)) return false;
        return level.dimension() != Wormholes.ULTRA_MEGALOPOLIS || !MegaloKeepOut.isInside(zone, to);
    }

    private static @Nullable Vec3 findStandingPos(ServerLevel level, double x, double y, double z) {
        for (double up : new double[]{MAX_STEP, 0.51, 0.01}) {
            AABB box = getPlayerBox(new Vec3(x, y + up, z));
            if (!level.noBlockCollision(null, box)) continue;
            double fall = up + MAX_STEP;
            var blocks = level.getBlockCollisions(null, box.expandTowards(0, -fall, 0));
            double down = Shapes.collide(Direction.Axis.Y, box, blocks, -fall);
            if (down <= -fall + 1e-4) return null;
            return new Vec3(x, y + up + down, z);
        }
        return null;
    }

    private static AABB getPlayerBox(Vec3 pos) {
        return new AABB(pos.x - WIDTH / 2, pos.y, pos.z - WIDTH / 2, pos.x + WIDTH / 2, pos.y + HEIGHT, pos.z + WIDTH / 2);
    }

    private static boolean hasRoom(ServerLevel level, Vec3 pos) {
        return level.noBlockCollision(null, getPlayerBox(pos));
    }

    private static boolean isNearPokemon(ServerLevel level, Vec3 pos) {
        return !level.getEntitiesOfClass(PokemonEntity.class, getPlayerBox(pos).inflate(1)).isEmpty();
    }

    private static boolean isHazardous(ServerLevel level, Vec3 pos) {
        BlockPos feet = BlockPos.containing(pos.x, pos.y + 0.01, pos.z);
        BlockPos below = BlockPos.containing(pos.x, pos.y - 0.01, pos.z);
        return level.getFluidState(feet).is(FluidTags.LAVA) || LandingGround.isHazard(level.getBlockState(feet))
                || LandingGround.isHazard(level.getBlockState(below));
    }

    private static double getFluidDepth(ServerLevel level, Vec3 at) {
        double top = at.y;
        BlockPos pos = BlockPos.containing(at.x, at.y + 0.01, at.z);
        for (int i = 0; i < 3 && !level.getFluidState(pos).isEmpty(); i++) {
            top = pos.getY() + level.getFluidState(pos).getHeight(level, pos);
            pos = pos.above();
        }
        return top - at.y;
    }
}
