package dev.hyperspacewormholes.usum.client;

import static dev.hyperspacewormholes.usum.ModelMotionPayload.KEY_SIZE;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.hyperspacewormholes.usum.ModelMotionPayload;
import java.util.*;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;

public final class ModelMotion {
    private static final Map<Integer, Motion> motions = new HashMap<>();
    private static final Deque<Boolean> pushed = new ArrayDeque<>();
    private static final float MIN_SCALE = 1e-4f;
    private static final int FORWARD = 1, UP = 2, SIDE = 3;
    private static final int PITCH = 4, YAW = 5, ROLL = 6;
    private static final int WIDTH = 7, HEIGHT = 8, DEPTH = 9;

    private record Motion(double start, List<Float> keys) {
        float getTime(int key) {
            return keys.get(key * KEY_SIZE);
        }

        int getLastKey() {
            return keys.size() / KEY_SIZE - 1;
        }

        float[] getValues(double time) {
            int next = 0;
            while (time > getTime(next)) next++;
            int from = Math.max(0, next - 1);
            float span = getTime(next) - getTime(from);
            float progress = span > 0 ? (float) Mth.clamp((time - getTime(from)) / span, 0, 1) : 0;
            float[] values = new float[KEY_SIZE];
            for (int i = 1; i < KEY_SIZE; i++) {
                values[i] = Mth.lerp(progress, keys.get(from * KEY_SIZE + i), keys.get(next * KEY_SIZE + i));
            }
            return values;
        }
    }

    static void add(ModelMotionPayload payload) {
        if (payload.keys().size() < KEY_SIZE) return;
        motions.put(payload.entity(), new Motion(MoveFxClient.getTime(0) + payload.delay() * 20.0, payload.keys()));
    }

    static void tick(double now) {
        motions.values().removeIf(motion -> now > motion.start + motion.getTime(motion.getLastKey()) * 20.0 + 1);
    }

    static void clear() {
        motions.clear();
        pushed.clear();
    }

    public static void push(LivingEntity entity, float partialTicks, PoseStack pose) {
        pushed.push(apply(entity, partialTicks, pose));
    }

    // Another mod can cancel the drawing before it starts
    public static void pop(PoseStack pose) {
        if (!pushed.isEmpty() && pushed.pop()) pose.popPose();
    }

    public static boolean apply(LivingEntity entity, float partialTicks, PoseStack pose) {
        if (motions.isEmpty() || !motions.containsKey(entity.getId())) return false;
        Motion motion = motions.get(entity.getId());
        double time = (MoveFxClient.getTime(partialTicks) - motion.start) / 20.0;
        if (time < motion.getTime(0) || time > motion.getTime(motion.getLastKey())) return false;
        float[] values = motion.getValues(time);
        float yaw = Mth.rotLerp(partialTicks, entity.yBodyRotO, entity.yBodyRot);
        float middle = entity.getBbHeight() / 2;
        pose.pushPose();
        pose.translate(0, middle, 0);
        pose.mulPose(Axis.YP.rotationDegrees(-yaw));
        pose.translate(-values[SIDE], values[UP], values[FORWARD]);
        pose.mulPose(Axis.YP.rotationDegrees(values[YAW]));
        pose.mulPose(Axis.XP.rotationDegrees(-values[PITCH]));
        pose.mulPose(Axis.ZP.rotationDegrees(values[ROLL]));
        if (values[WIDTH] != 1 || values[HEIGHT] != 1 || values[DEPTH] != 1) {
            pose.translate(0, -middle, 0);
            pose.scale(Math.max(values[WIDTH], MIN_SCALE), Math.max(values[HEIGHT], MIN_SCALE),
                    Math.max(values[DEPTH], MIN_SCALE));
            pose.translate(0, middle, 0);
        }
        pose.mulPose(Axis.YP.rotationDegrees(yaw));
        pose.translate(0, -middle, 0);
        return true;
    }
}
