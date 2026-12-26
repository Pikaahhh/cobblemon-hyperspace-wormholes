package dev.hyperspacewormholes.wormholes.ride;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import dev.hyperspacewormholes.wormholes.Wormholes;
import dev.hyperspacewormholes.wormholes.entity.WormholeEntity;
import dev.hyperspacewormholes.wormholes.world.Zone;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Finds each player a safe spot to stand when they come out of a wormhole. */
final class PassengerLandings {
    private static final int RANGE = 18;
    private static final double MOUTH_CLEAR = 8, APART = 2, SPOT_CLEAR = 18, STEP = 1.01, NEARBY = 40;
    private static final double WIDTH = 0.6, HEIGHT = 1.8;
    private static final double[] MOUTH_STEPS = {MOUTH_CLEAR, 7, 6, 5, 4}, APART_STEPS = {APART, 1.5, 1};
    private static final double[] ZONE_MOUTH_STEPS = {2, 1.5, 1};
    private static final double MOUTH_WIDE = WormholeEntity.RIM * 0.8;

    private record Cell(int dx, int dz, Vec3 at, boolean edge) {}

    private record Hole(Vec3 centre, @Nullable Vec3 facing, double wide) {
        static Hole of(WormholeEntity wormhole, Vec3 arrival) {
            float yaw = wormhole.getYRot() * Mth.DEG_TO_RAD, pitch = wormhole.getXRot() * Mth.DEG_TO_RAD;
            Vec3 facing = new Vec3(-Mth.sin(yaw) * Mth.cos(pitch), -Mth.sin(pitch), Mth.cos(yaw) * Mth.cos(pitch));
            boolean ahead = arrival.add(0, HEIGHT / 2, 0).subtract(wormhole.center()).dot(facing) > 0;
            return new Hole(wormhole.center(), ahead ? facing : null, MOUTH_WIDE * wormhole.getScale());
        }

        boolean behind(Vec3 at) {
            return facing != null && at.add(0, HEIGHT / 2, 0).subtract(centre).dot(facing) <= 0;
        }

        double distance(Vec3 at) {
            Vec3 offset = at.add(0, HEIGHT / 2, 0).subtract(centre);
            if (facing == null) return Math.max(0, offset.length() - wide);
            double along = offset.dot(facing);
            return Math.hypot(along, Math.max(0, offset.subtract(facing.scale(along)).length() - wide));
        }
    }

    private PassengerLandings() {}

    static boolean atZoneArrival(ServerLevel level, Vec3 at) {
        Zone zone = UltraZones.of(level);
        if (zone == null) return false;
        return Vec3.atBottomCenterOf(zone.near(at.x, at.z).arrival()).distanceToSqr(at) < 0.01;
    }

    static List<Vec3> around(ServerLevel level, Vec3 arrival, float yaw, int count, Collection<ServerPlayer> ours,
                             @Nullable WormholeEntity exit, boolean hold) {
        level.getChunk(BlockPos.containing(arrival));
        Vec3 floor = standingSpot(level, arrival.x, arrival.y, arrival.z);
        Vec3 from = floor != null ? floor : arrival;
        List<Hole> holes = new ArrayList<>();
        AABB nearby = new AABB(from, from).inflate(NEARBY);
        for (WormholeEntity wormhole : level.getEntitiesOfClass(WormholeEntity.class, nearby)) {
            if (wormhole != exit && !wormhole.isClosing()) holes.add(Hole.of(wormhole, from));
        }
        if (exit != null) holes.add(Hole.of(exit, from));
        List<Vec3> taken = new ArrayList<>();
        for (ServerPlayer player : level.players()) {
            if (!player.isSpectator() && player.isAlive() && !ours.contains(player)) taken.add(player.position());
        }
        List<Cell> cells = findCells(level, from, floor != null);
        List<Vec3> spots = new ArrayList<>();
        Vec3 ahead = new Vec3(-Mth.sin(yaw * Mth.DEG_TO_RAD), 0, Mth.cos(yaw * Mth.DEG_TO_RAD));
        boolean zoneArrival = atZoneArrival(level, arrival);
        double[] mouthSteps = zoneArrival ? ZONE_MOUTH_STEPS : MOUTH_STEPS;
        for (int i = 0; i < count; i++) {
            Vec3 driver = i == 0 ? null : spots.getFirst();
            Vec3 at;
            if (hold && i == 0) {
                at = arrival;
            } else if (zoneArrival && i == 0 && nearestTaken(taken, from) >= 1) {
                at = from;
            } else {
                double exitDistance = driver == null || exit == null ? 0 : mouthDistance(holes, driver) - 0.01;
                at = pickSpot(cells, holes, taken, i == 0 ? from : driver, ahead, exitDistance, mouthSteps);
            }
            spots.add(at == null ? from : at);
            taken.add(spots.getLast());
        }
        return spots;
    }

    private static @Nullable Vec3 pickSpot(List<Cell> cells, List<Hole> holes, List<Vec3> taken, Vec3 near, Vec3 ahead,
                                           double exitDistance, double[] mouthSteps) {
        for (boolean edges : new boolean[]{false, true}) {
            for (double least : new double[]{exitDistance, 0}) {
                for (double apart : APART_STEPS) {
                    for (double clear : mouthSteps) {
                        Vec3 at = closestCell(cells, holes, taken, near, ahead, Math.max(least, clear), apart, edges);
                        if (at != null) return at;
                    }
                }
            }
        }
        Vec3 best = null;
        double most = -2;
        for (Cell cell : cells) {
            double apart = nearestTaken(taken, cell.at);
            double score = Math.min(mouthDistance(holes, cell.at), 4 * apart);
            if (apart > 0 && score > most) {
                most = score;
                best = cell.at;
            }
        }
        return best;
    }

    private static @Nullable Vec3 closestCell(List<Cell> cells, List<Hole> holes, List<Vec3> taken, Vec3 near, Vec3 ahead,
                                              double clear, double apart, boolean edges) {
        Vec3 best = null;
        double least = Double.MAX_VALUE;
        for (Cell cell : cells) {
            if (cell.edge && !edges || mouthDistance(holes, cell.at) < clear || nearestTaken(taken, cell.at) < apart) continue;
            Vec3 offset = cell.at.subtract(near);
            double cost = offset.length() + 0.5 * Math.max(0, offset.dot(ahead));
            if (cost < least) {
                least = cost;
                best = cell.at;
            }
        }
        return best;
    }

    private static double mouthDistance(List<Hole> holes, Vec3 at) {
        double least = Double.MAX_VALUE;
        for (Hole hole : holes) least = Math.min(least, hole.behind(at) ? -1 : hole.distance(at));
        return least;
    }

    private static double nearestTaken(List<Vec3> taken, Vec3 at) {
        double least = Double.MAX_VALUE;
        for (Vec3 other : taken) {
            if (Math.abs(other.y - at.y) < 3) least = Math.min(least, Math.hypot(other.x - at.x, other.z - at.z));
        }
        return least;
    }

    private static List<Cell> findCells(ServerLevel level, Vec3 from, boolean floor) {
        Zone zone = UltraZones.of(level);
        if (zone != null) zone = zone.near(from.x, from.z);
        boolean walled = zone != null && zone.allows(from.x, from.y, from.z);
        Vec3 spot = zone != null && zone.spot() != null ? zone.standOn(zone.spot()) : null;
        double keep = spot == null ? 0 : Math.min(SPOT_CLEAR, from.distanceTo(spot));
        double depth = fluidDepth(level, from);
        Set<Long> seen = new HashSet<>();
        ArrayDeque<Cell> open = new ArrayDeque<>();
        List<Cell> cells = new ArrayList<>();
        open.add(new Cell(0, 0, from, false));
        seen.add(0L);
        while (!open.isEmpty()) {
            Cell cell = open.poll();
            List<Cell> next = new ArrayList<>(4);
            int edges = 0;
            for (Direction side : Direction.Plane.HORIZONTAL) {
                int dx = cell.dx + side.getStepX(), dz = cell.dz + side.getStepZ();
                double x = from.x + dx, z = from.z + dz;
                level.getChunk(BlockPos.containing(x, from.y, z));
                Vec3 flat = new Vec3(x, from.y, z);
                Vec3 at;
                if (floor) at = standingSpot(level, x, cell.at.y, z);
                else at = hasRoom(level, flat) ? flat : null;
                if (at == null) {
                    if (floor && hasRoom(level, new Vec3(x, cell.at.y, z))) edges++;
                    continue;
                }
                next.add(new Cell(dx, dz, at, false));
            }
            boolean stands = floor || hasRoom(level, cell.at);
            if (stands && !onPokemon(level, cell.at) && (spot == null || cell.at.distanceTo(spot) >= keep - 0.01)) {
                cells.add(new Cell(cell.dx, cell.dz, cell.at, edges > 0));
            }
            for (Cell side : next) {
                if (side.dx * side.dx + side.dz * side.dz > RANGE * RANGE) continue;
                if (!seen.add(((long) side.dx << 32) ^ (side.dz & 0xffffffffL))) continue;
                if (walled) {
                    if (!zone.allows(side.at.x, side.at.y, side.at.z) || zone.crossed(cell.at, side.at, HEIGHT)) continue;
                    if (level.dimension() == Wormholes.ULTRA_MEGALOPOLIS && MegaloKeepOut.inside(zone, side.at)) continue;
                }
                if (isHazardous(level, side.at) || fluidDepth(level, side.at) > depth + 0.05) continue;
                open.add(side);
            }
        }
        return cells;
    }

    private static @Nullable Vec3 standingSpot(ServerLevel level, double x, double y, double z) {
        for (double up : new double[]{STEP, 0.51, 0.01}) {
            AABB box = box(x, y + up, z);
            if (!level.noBlockCollision(null, box)) continue;
            double fall = up + STEP;
            double down = Shapes.collide(Direction.Axis.Y, box,
                    level.getBlockCollisions(null, box.expandTowards(0, -fall, 0)), -fall);
            return down <= -fall + 1e-4 ? null : new Vec3(x, y + up + down, z);
        }
        return null;
    }

    private static AABB box(double x, double y, double z) {
        return new AABB(x - WIDTH / 2, y, z - WIDTH / 2, x + WIDTH / 2, y + HEIGHT, z + WIDTH / 2);
    }

    private static boolean hasRoom(ServerLevel level, Vec3 at) {
        return level.noBlockCollision(null, box(at.x, at.y, at.z));
    }

    private static boolean onPokemon(ServerLevel level, Vec3 at) {
        return !level.getEntitiesOfClass(PokemonEntity.class, box(at.x, at.y, at.z).inflate(1)).isEmpty();
    }

    private static boolean isHazardous(ServerLevel level, Vec3 at) {
        BlockPos in = BlockPos.containing(at.x, at.y + 0.01, at.z), under = BlockPos.containing(at.x, at.y - 0.01, at.z);
        return level.getFluidState(in).is(FluidTags.LAVA) || WormholeDestinations.isHazard(level.getBlockState(in))
                || WormholeDestinations.isHazard(level.getBlockState(under));
    }

    private static double fluidDepth(ServerLevel level, Vec3 at) {
        double top = at.y;
        BlockPos.MutableBlockPos pos = BlockPos.containing(at.x, at.y + 0.01, at.z).mutable();
        for (int i = 0; i < 3; i++) {
            FluidState fluid = level.getFluidState(pos);
            if (fluid.isEmpty()) break;
            top = pos.getY() + fluid.getHeight(level, pos);
            pos.move(Direction.UP);
        }
        return top - at.y;
    }
}
