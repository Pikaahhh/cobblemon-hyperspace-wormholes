package dev.hyperspacewormholes.wormholes.client.battlecamera;

import dev.hyperspacewormholes.wormholes.client.battlecamera.BattleCamera.Pose;
import java.util.List;
import java.util.stream.*;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.*;
import org.jetbrains.annotations.Nullable;

final class ShotFraming {
    static final Vec3 UP = new Vec3(0, 1, 0);
    private static final double FILL = 0.88;
    // Everyone has to fit between these. -1 is the bottom of the screen and 1 is the top
    private static final double TOP = 0.86, BOTTOM = -0.5;
    private static final double MAX_DISTANCE = 240;
    private static final int SEARCH_STEPS = 40;

    private record Lift(double lowest, double highest) {}

    static Pose fit(Minecraft mc, Vec3 forward, double fov, List<AABB> boxes) {
        Vec3 right = forward.cross(UP).normalize();
        Vec3 up = right.cross(forward);
        double tall = Math.tan(Math.toRadians(fov / 2));
        double across = tall * FILL * getAspectRatio(mc);
        Vec3 centre = boxes.stream().reduce(AABB::minmax).get().getCenter();
        List<Vec3> corners = boxes.stream().flatMap(ShotFraming::getCorners).map(corner -> corner.subtract(centre)).toList();

        double tooClose = 0;
        double distance = MAX_DISTANCE;
        for (int step = 0; step < SEARCH_STEPS; step++) {
            double middle = (tooClose + distance) / 2;
            if (getLift(corners, forward, right, up, middle, tall, across) != null) distance = middle;
            else tooClose = middle;
        }

        Lift lift = getLift(corners, forward, right, up, distance, tall, across);
        double raise = lift != null ? (lift.lowest + lift.highest) / 2 : 0;
        Vec3 pos = centre.subtract(forward.scale(distance)).add(up.scale(raise));
        return new Pose(pos, pos.add(forward.scale(distance)), UP, fov);
    }

    private static @Nullable Lift getLift(List<Vec3> corners, Vec3 forward, Vec3 right, Vec3 up, double distance,
                                          double tall, double across) {
        double lowest = -Double.MAX_VALUE;
        double highest = Double.MAX_VALUE;
        for (Vec3 corner : corners) {
            double depth = corner.dot(forward) + distance;
            double y = corner.dot(up);
            if (depth <= 0.5 || Math.abs(corner.dot(right)) > depth * across) return null;
            lowest = Math.max(lowest, y - depth * tall * TOP);
            highest = Math.min(highest, y - depth * tall * BOTTOM);
        }
        return lowest <= highest ? new Lift(lowest, highest) : null;
    }

    static boolean areInFrame(Minecraft mc, Pose pose, List<AABB> boxes) {
        return boxes.stream().allMatch(box -> isInFrame(mc, pose, box));
    }

    static boolean isInFrame(Minecraft mc, Pose pose, AABB box) {
        Vec3 forward = pose.look().subtract(pose.pos()).normalize();
        Vec3 right = forward.cross(UP).normalize();
        Vec3 up = right.cross(forward);
        double tall = Math.tan(Math.toRadians(pose.fov() / 2));
        double across = tall * getAspectRatio(mc);
        return getCorners(box).map(corner -> corner.subtract(pose.pos())).allMatch(p -> {
            double depth = p.dot(forward);
            return depth > 0 && Math.abs(p.dot(right)) <= depth * across && Math.abs(p.dot(up)) <= depth * tall;
        });
    }

    private static Stream<Vec3> getCorners(AABB box) {
        return IntStream.range(0, 8).mapToObj(corner -> new Vec3(
                (corner & 1) == 0 ? box.minX : box.maxX,
                (corner & 2) == 0 ? box.minY : box.maxY,
                (corner & 4) == 0 ? box.minZ : box.maxZ));
    }

    private static double getAspectRatio(Minecraft mc) {
        return (double) mc.getWindow().getWidth() / Math.max(1, mc.getWindow().getHeight());
    }
}
