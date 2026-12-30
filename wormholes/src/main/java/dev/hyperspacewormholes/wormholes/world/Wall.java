package dev.hyperspacewormholes.wormholes.world;

import java.util.*;
import java.util.stream.*;
import net.minecraft.world.phys.Vec3;

public record Wall(Vec3 from, Vec3 to) {
    private static final int PASSES = 4;
    private static final double EPSILON = 1e-6;
    private static final double SLACK = 0.05;

    public Wall {
        boolean isNarrow = Math.abs(to.x - from.x) < EPSILON;
        boolean isShort = Math.abs(to.z - from.z) < EPSILON;
        boolean isFlat = Math.abs(to.y - from.y) < EPSILON;
        if (isNarrow && isShort) throw new IllegalArgumentException("a wall needs two different corners");
        if (isFlat && (isNarrow || isShort)) throw new IllegalArgumentException("one corner of the wall needs to be higher");
    }

    public boolean isFlat() {
        return Math.abs(to.y - from.y) < EPSILON;
    }

    private double getBottom() {
        return Math.min(from.y, to.y);
    }

    private double getTop() {
        return Math.max(from.y, to.y);
    }

    public double getWidth() {
        if (isFlat()) return Math.abs(to.x - from.x);
        return Math.hypot(to.x - from.x, to.z - from.z);
    }

    public double getHeight() {
        if (isFlat()) return Math.abs(to.z - from.z);
        return getTop() - getBottom();
    }

    // One wall can push you into another and it takes a few goes to sort out
    public static Vec3 stopMovement(List<Wall> walls, Vec3 pos, Vec3 move, double halfWidth, double height) {
        for (int pass = 0; pass < PASSES; pass++) {
            Vec3 before = move;
            for (Wall wall : walls) {
                if (wall.isFlat()) move = wall.stopFlat(pos, move, halfWidth, height);
                else move = wall.stopUpright(pos, move, halfWidth, height);
            }
            if (move.distanceToSqr(before) < EPSILON * EPSILON) return move;
        }
        return new Vec3(0, move.y, 0);
    }

    private Vec3 stopUpright(Vec3 pos, Vec3 move, double halfWidth, double height) {
        if (pos.y + Math.min(0, move.y) >= getTop() || pos.y + height + Math.max(0, move.y) <= getBottom()) return move;
        Vec3 dir = getDirection();
        double away = getDistanceFrom(pos, dir);
        double side = away >= 0 ? 1 : -1;
        double after = away + move.x * dir.z - move.z * dir.x;
        if (side * after >= halfWidth || side * (after - away) >= 0) return move;

        boolean isInWall = Math.abs(away) <= halfWidth;
        double hit = isInWall ? 0 : (Math.abs(away) - halfWidth) / (Math.abs(away) - side * after);
        double start = getDistanceAlong(pos.add(move.scale(hit)), dir);
        double end = getDistanceAlong(pos.add(move), dir);
        if (Math.max(start, end) < -halfWidth || Math.min(start, end) > getWidth() + halfWidth) return move;

        // If you're already in it you stay where you are. Pushing you all the way out would be a jump
        double pushBack = (isInWall ? away : side * halfWidth) - after;
        return move.add(dir.z * pushBack, 0, -dir.x * pushBack);
    }

    private Vec3 stopFlat(Vec3 pos, Vec3 move, double halfWidth, double height) {
        double feet = pos.y;
        double head = pos.y + height;
        double y = from.y;
        boolean hitsFloor = move.y < 0 && feet >= y - EPSILON && feet + move.y < y;
        boolean hitsCeiling = move.y > 0 && head <= y + EPSILON && head + move.y > y;
        if (!hitsFloor && !hitsCeiling) return move;
        double left = hitsFloor ? y - feet : y - head;
        Vec3 hit = pos.add(move.scale(Math.clamp(left / move.y, 0, 1)));
        return covers(hit, halfWidth) ? new Vec3(move.x, left, move.z) : move;
    }

    public boolean hasCrossed(Vec3 a, Vec3 b, double height) {
        if (isFlat()) {
            boolean down = a.y >= from.y - SLACK && b.y < from.y - SLACK;
            boolean up = a.y + height <= from.y + SLACK && b.y + height > from.y + SLACK;
            return (down || up) && covers(b, 0);
        }
        Vec3 dir = getDirection();
        double before = getDistanceFrom(a, dir);
        double after = getDistanceFrom(b, dir);
        if (before * after >= 0) return false;
        Vec3 hit = a.lerp(b, before / (before - after));
        double distance = getDistanceAlong(hit, dir);
        return distance >= 0 && distance <= getWidth() && hit.y < getTop() && hit.y + height > getBottom();
    }

    private Vec3 getDirection() {
        return new Vec3((to.x - from.x) / getWidth(), 0, (to.z - from.z) / getWidth());
    }

    private double getDistanceFrom(Vec3 pos, Vec3 dir) {
        return (pos.x - from.x) * dir.z - (pos.z - from.z) * dir.x;
    }

    private double getDistanceAlong(Vec3 pos, Vec3 dir) {
        return (pos.x - from.x) * dir.x + (pos.z - from.z) * dir.z;
    }

    public static boolean isClosed(List<Wall> walls) {
        Map<?, Long> corners = walls.stream().filter(wall -> !wall.isFlat()).flatMap(wall -> Stream.of(wall.from, wall.to))
                .collect(Collectors.groupingBy(at -> List.of(Math.round(at.x * 100), Math.round(at.z * 100)), Collectors.counting()));
        return !corners.isEmpty() && corners.values().stream().allMatch(count -> count % 2 == 0);
    }

    // You're inside if a line going out crosses an odd number of walls
    public static boolean isInside(List<Wall> walls, Vec3 pos) {
        boolean inside = false;
        for (Wall wall : walls) {
            Vec3 a = wall.from;
            Vec3 b = wall.to;
            boolean isLevel = a.z > pos.z != b.z > pos.z;
            if (wall.isFlat() || !isLevel) continue;
            if (pos.x < (b.x - a.x) * (pos.z - a.z) / (b.z - a.z) + a.x) inside = !inside;
        }
        return inside;
    }

    public static double getDistance(List<Wall> walls, Vec3 pos) {
        double best = Double.MAX_VALUE;
        for (Wall wall : walls) {
            if (wall.isFlat()) continue;
            double x = pos.x - wall.from.x;
            double z = pos.z - wall.from.z;
            double dx = wall.to.x - wall.from.x;
            double dz = wall.to.z - wall.from.z;
            double t = Math.clamp((x * dx + z * dz) / (dx * dx + dz * dz), 0, 1);
            best = Math.min(best, Math.hypot(x - dx * t, z - dz * t));
        }
        return best;
    }

    private boolean covers(Vec3 pos, double halfWidth) {
        return pos.x > Math.min(from.x, to.x) - halfWidth && pos.x < Math.max(from.x, to.x) + halfWidth
                && pos.z > Math.min(from.z, to.z) - halfWidth && pos.z < Math.max(from.z, to.z) + halfWidth;
    }

    public boolean isStandingOn(Vec3 feet, double halfWidth) {
        return isFlat() && Math.abs(feet.y - from.y) < SLACK && covers(feet, halfWidth);
    }

    public Vec3 getPoint(double across, double up) {
        double x = from.x + (to.x - from.x) * across;
        if (isFlat()) return new Vec3(x, from.y, from.z + (to.z - from.z) * up);
        return new Vec3(x, getBottom() + (getTop() - getBottom()) * up, from.z + (to.z - from.z) * across);
    }

    public double distanceTo(Vec3 pos) {
        double best = Double.MAX_VALUE;
        for (int i = 0; i <= 20; i++) {
            for (int j = 0; j <= 20; j++) best = Math.min(best, getPoint(i / 20.0, j / 20.0).distanceTo(pos));
        }
        return best;
    }
}
