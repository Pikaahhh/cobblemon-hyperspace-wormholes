package dev.hyperspacewormholes.wormholes.world;

import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** An invisible flat wall between two corners in an Ultra Beast world. */
public record Wall(Vec3 from, Vec3 to) {
    private static final int PASSES = 4;
    private static final double EPSILON = 1e-6, SLACK = 0.05;

    public Wall {
        double x = Math.abs(to.x - from.x), y = Math.abs(to.y - from.y), z = Math.abs(to.z - from.z);
        boolean tooSmall = y < EPSILON ? x < EPSILON || z < EPSILON : x < EPSILON && z < EPSILON;
        if (tooSmall) {
            throw new IllegalArgumentException("a wall needs two different corners");
        }
    }

    public boolean flat() {
        return Math.abs(to.y - from.y) < EPSILON;
    }

    private double bottom() {
        return Math.min(from.y, to.y);
    }

    private double top() {
        return Math.max(from.y, to.y);
    }

    public static Vec3 stop(List<Wall> walls, Vec3 pos, Vec3 move, double half, double height) {
        for (int pass = 0; pass < PASSES; pass++) {
            Vec3 before = move;
            for (Wall wall : walls) {
                move = wall.flat() ? wall.stopFlat(pos, move, half, height) : wall.stopUpright(pos, move, half, height);
            }
            if (move.distanceToSqr(before) < EPSILON * EPSILON) return move;
        }
        return new Vec3(0, move.y, 0);
    }

    private Vec3 stopUpright(Vec3 pos, Vec3 move, double half, double height) {
        if (pos.y + Math.min(0, move.y) >= top() || pos.y + height + Math.max(0, move.y) <= bottom()) return move;
        double length = Math.hypot(to.x - from.x, to.z - from.z);
        double dirX = (to.x - from.x) / length, dirZ = (to.z - from.z) / length;
        double away = across(pos, dirX, dirZ);
        double side = away >= 0 ? 1 : -1;
        double after = away + move.x * dirZ - move.z * dirX;
        if (side * after >= half || side * (after - away) >= 0) return move;
        double hit = Math.abs(away) <= half ? 0 : (Math.abs(away) - half) / (Math.abs(away) - side * after);
        double start = along(pos.add(move.scale(hit)), dirX, dirZ), end = along(pos.add(move), dirX, dirZ);
        if (Math.max(start, end) < -half || Math.min(start, end) > length + half) return move;
        double back = (Math.abs(away) > half ? side * half : away) - after;
        return move.add(dirZ * back, 0, -dirX * back);
    }

    private Vec3 stopFlat(Vec3 pos, Vec3 move, double half, double height) {
        double feet = pos.y, head = pos.y + height, y = from.y;
        boolean down = move.y < 0 && feet >= y - EPSILON && feet + move.y < y;
        boolean up = move.y > 0 && head <= y + EPSILON && head + move.y > y;
        if (!down && !up) return move;
        double left = down ? y - feet : y - head;
        return covers(pos.add(move.scale(Math.clamp(left / move.y, 0, 1))), half) ? new Vec3(move.x, left, move.z) : move;
    }

    public boolean crossed(Vec3 a, Vec3 b, double height) {
        if (flat()) {
            boolean down = a.y >= from.y - SLACK && b.y < from.y - SLACK;
            boolean up = a.y + height <= from.y + SLACK && b.y + height > from.y + SLACK;
            return (down || up) && covers(b, 0);
        }
        double length = Math.hypot(to.x - from.x, to.z - from.z);
        double dirX = (to.x - from.x) / length, dirZ = (to.z - from.z) / length;
        double before = across(a, dirX, dirZ), after = across(b, dirX, dirZ);
        if (before * after >= 0) return false;
        Vec3 hit = a.lerp(b, before / (before - after));
        double distance = along(hit, dirX, dirZ);
        return distance >= 0 && distance <= length && hit.y < top() && hit.y + height > bottom();
    }

    public static boolean closed(List<Wall> walls) {
        Map<Long, Integer> ends = new HashMap<>();
        for (Wall wall : walls) {
            if (wall.flat()) continue;
            for (Vec3 end : new Vec3[]{wall.from, wall.to}) {
                long key = Math.round(end.x * 100) << 32 ^ Math.round(end.z * 100) & 0xffffffffL;
                ends.merge(key, 1, Integer::sum);
            }
        }
        return !ends.isEmpty() && ends.values().stream().allMatch(count -> count % 2 == 0);
    }

    public static boolean inside(List<Wall> walls, Vec3 pos) {
        boolean inside = false;
        for (Wall wall : walls) {
            if (wall.flat()) continue;
            Vec3 a = wall.from, b = wall.to;
            if (a.z > pos.z != b.z > pos.z && pos.x < (b.x - a.x) * (pos.z - a.z) / (b.z - a.z) + a.x) inside = !inside;
        }
        return inside;
    }

    public static double distance(List<Wall> walls, Vec3 pos) {
        double best = Double.MAX_VALUE;
        for (Wall wall : walls) {
            if (wall.flat()) continue;
            double dx = wall.to.x - wall.from.x, dz = wall.to.z - wall.from.z;
            double t = Math.clamp(((pos.x - wall.from.x) * dx + (pos.z - wall.from.z) * dz) / (dx * dx + dz * dz), 0, 1);
            best = Math.min(best, Math.hypot(pos.x - wall.from.x - dx * t, pos.z - wall.from.z - dz * t));
        }
        return best;
    }

    private double across(Vec3 pos, double dirX, double dirZ) {
        return (pos.x - from.x) * dirZ - (pos.z - from.z) * dirX;
    }

    private double along(Vec3 pos, double dirX, double dirZ) {
        return (pos.x - from.x) * dirX + (pos.z - from.z) * dirZ;
    }

    private boolean covers(Vec3 pos, double half) {
        return pos.x > Math.min(from.x, to.x) - half && pos.x < Math.max(from.x, to.x) + half
                && pos.z > Math.min(from.z, to.z) - half && pos.z < Math.max(from.z, to.z) + half;
    }

    public boolean holdsUp(Vec3 feet, double half) {
        return flat() && Math.abs(feet.y - from.y) < SLACK && covers(feet, half);
    }

    public Vec3 point(double across, double up) {
        return flat() ? new Vec3(from.x + (to.x - from.x) * across, from.y, from.z + (to.z - from.z) * up)
                : new Vec3(from.x + (to.x - from.x) * across, bottom() + (top() - bottom()) * up, from.z + (to.z - from.z) * across);
    }

    public double width() {
        return flat() ? Math.abs(to.x - from.x) : Math.hypot(to.x - from.x, to.z - from.z);
    }

    public double height() {
        return flat() ? Math.abs(to.z - from.z) : top() - bottom();
    }

    public double distanceTo(Vec3 pos) {
        double best = Double.MAX_VALUE;
        for (int i = 0; i <= 20; i++) {
            for (int j = 0; j <= 20; j++) best = Math.min(best, point(i / 20.0, j / 20.0).distanceTo(pos));
        }
        return best;
    }
}
