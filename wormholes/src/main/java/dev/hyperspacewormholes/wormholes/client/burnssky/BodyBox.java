package dev.hyperspacewormholes.wormholes.client.burnssky;

import com.cobblemon.mod.common.client.render.models.blockbench.*;
import com.cobblemon.mod.common.client.render.models.blockbench.pose.Bone;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.*;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.*;
import org.joml.Matrix4f;
import org.joml.Vector3f;

// One cube of a model where it is in the world right now, turned any way. Extents are half its size along each axis
record BodyBox(Vec3 centre, Vector3f[] axes, float[] extents, AABB bounds, boolean jaw) {
    static List<BodyBox> findAll(Entity entity, PosableModel model, PosableState state) {
        PoseStack pose = new PoseStack();
        pose.last().pose().set(state.getLocatorStates().get("root").getMatrix()).rotateZ(-180f * Mth.DEG_TO_RAD);
        Vec3 pos = entity.getPosition(state.getPartialTicks());
        List<BodyBox> boxes = new ArrayList<>();
        for (Bone bone : model.getRootPart().getChildren().values()) {
            if (!((Object) bone instanceof ModelPart part) || !part.visible) continue;
            boolean jawPart = part == model.getRelevantPartsByName().get("jaw");
            part.visit(pose, (cubePose, path, index, cube) ->
                    boxes.add(create(cubePose.pose(), cube, pos, jawPart || path.endsWith("/jaw"))));
        }
        return boxes;
    }

    private static BodyBox create(Matrix4f matrix, ModelPart.Cube cube, Vec3 pos, boolean jaw) {
        Vector3f from = new Vector3f(cube.minX, cube.minY, cube.minZ).div(16f);
        Vector3f to = new Vector3f(cube.maxX, cube.maxY, cube.maxZ).div(16f);
        Vector3f size = new Vector3f(to).sub(from);
        Vector3f middle = matrix.transformPosition(from.add(to).div(2f));

        Vector3f[] axes = new Vector3f[3];
        float[] extents = new float[3];
        Vector3f half = new Vector3f();
        for (int i = 0; i < 3; i++) {
            Vector3f axis = matrix.getColumn(i, new Vector3f());
            float scale = axis.length();
            if (scale > 1e-6f) axis.div(scale);
            axes[i] = axis;
            float extent = size.get(i) / 2 * scale;
            extents[i] = extent;
            half.add(Math.abs(axis.x) * extent, Math.abs(axis.y) * extent, Math.abs(axis.z) * extent);
        }
        Vec3 centre = pos.add(middle.x, middle.y, middle.z);
        AABB bounds = AABB.ofSize(centre, half.x * 2, half.y * 2, half.z * 2);
        return new BodyBox(centre, axes, extents, bounds, jaw);
    }

    Vec3 getFrontPoint(Vec3 along) {
        int best = 0;
        double bestDot = 0;
        for (int i = 0; i < 3; i++) {
            double dot = axes[i].x * along.x + axes[i].y * along.y + axes[i].z * along.z;
            if (Math.abs(dot) <= Math.abs(bestDot)) continue;
            best = i;
            bestDot = dot;
        }
        return moveAlong(centre, best, Math.signum(bestDot) * extents[best]);
    }

    double getReach(Vec3 head, Vec3 ahead) {
        return getFrontPoint(ahead).subtract(head).dot(ahead);
    }

    // There's no simple formula for this. It takes the closest point on the box, then the closest one to that on the ball,
    // then goes back and forth until they barely move. The ball is a cylinder here because its cubes spin
    double getDistance(Vec3 ball, double radius, double half) {
        Vec3 onBall = ball;
        Vec3 onBox = ball;
        for (int i = 0; i < 12; i++) {
            Vec3 offset = onBall.subtract(centre);
            onBox = centre;
            for (int j = 0; j < 3; j++) {
                double along = offset.x * axes[j].x + offset.y * axes[j].y + offset.z * axes[j].z;
                onBox = moveAlong(onBox, j, Mth.clamp(along, -extents[j], extents[j]));
            }
            double x = onBox.x - ball.x, z = onBox.z - ball.z;
            double across = Math.sqrt(x * x + z * z);
            double scale = across > radius ? radius / across : 1;
            double y = Mth.clamp(onBox.y, ball.y - half, ball.y + half);
            onBall = new Vec3(ball.x + x * scale, y, ball.z + z * scale);
        }
        return onBox.distanceTo(onBall);
    }

    private Vec3 moveAlong(Vec3 from, int axis, double distance) {
        return from.add(axes[axis].x * distance, axes[axis].y * distance, axes[axis].z * distance);
    }
}
