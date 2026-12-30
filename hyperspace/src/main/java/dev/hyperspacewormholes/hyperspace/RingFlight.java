package dev.hyperspacewormholes.hyperspace;

import static dev.hyperspacewormholes.hyperspace.HoopaRings.TAG;
import static dev.hyperspacewormholes.hyperspace.HoopaRings.addPose;
import static dev.hyperspacewormholes.hyperspace.HoopaRings.createDisplay;
import static dev.hyperspacewormholes.hyperspace.HoopaRings.createDust;
import static dev.hyperspacewormholes.hyperspace.HoopaRings.sendPoses;
import static dev.hyperspacewormholes.hyperspace.HoopaRings.spawnParticles;

import java.util.*;
import java.util.function.DoubleFunction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Display;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

record RingFlight(Vec3 from, Vec3 to, float yaw, HoopaBody.Wrist wrist, Quaternionf openRotation, float size, int ticks,
                  boolean returning) {
    private static final double SPIN_PER_TICK = 16;
    private static final double THROW_CURVE = 0.42;
    private static final double EASE_POWER = 1.6;
    private static final int TRAIL_YELLOW = 0xFFE145;
    private static final int TRAIL_ORANGE = 0xF9C539;

    Display.ItemDisplay start(ServerLevel level, int delay, Runnable onArrive) {
        Quaternionf heldRotation = HoopaBody.rotateByYaw(yaw, wrist.rotation());
        Quaternionf startRotation = returning ? openRotation : heldRotation;
        Quaternionf endRotation = returning ? heldRotation : openRotation;
        ItemStack thrown = new ItemStack(ModItems.HOOPA_THROWN_RING.get());
        Display.ItemDisplay ring = Scenes.spawn(level, createDisplay(level, from, thrown, startRotation, size), TAG);

        Vec3 hand = returning ? to : from;
        Vec3 curvePoint = hand.add(HoopaBody.rotateByYaw(yaw, wrist.direction()).scale(from.distanceTo(to) * THROW_CURVE));
        DoubleFunction<Vec3> path = progress -> getCurvePos(curvePoint, ease(progress));
        sendPoses(ring, createPoses(path, startRotation, endRotation));

        for (int halfTick = 0; halfTick < ticks * 2; halfTick++) {
            Vec3 trailPos = path.apply(halfTick / 2.0 / ticks);
            boolean bright = halfTick % 2 == 0;
            Scenes.runLater(delay + halfTick / 2, () -> {
                if (!ring.isRemoved()) spawnTrail(level, trailPos, bright);
            });
        }

        Scenes.runLater(delay + ticks, () -> {
            if (returning && !ring.isRemoved()) spawnParticles(level, createDust(TRAIL_YELLOW, 1.1f), to, 10, 0.12, 0);
            Scenes.remove(ring);
            onArrive.run();
        });
        return ring;
    }

    private List<Float> createPoses(DoubleFunction<Vec3> path, Quaternionf startRotation, Quaternionf endRotation) {
        // Quarter turns only. Anything else and the ring ends up crooked
        long quarterTurns = Math.max(1, Math.round(ticks * SPIN_PER_TICK / 90));
        double spin = Math.toRadians(quarterTurns * 90) * (returning ? -1 : 1);
        List<Float> poses = new ArrayList<>();
        for (int i = 1; i <= ticks; i++) {
            double progress = (double) i / ticks;
            double turned = progress * progress * (3 - 2 * progress);
            Quaternionf rotation = new Quaternionf(startRotation).slerp(endRotation, (float) turned)
                    .rotateZ((float) (spin * ease(progress)));
            addPose(poses, path.apply(progress).subtract(from), rotation, size);
        }
        return poses;
    }

    private double ease(double progress) {
        if (returning) return Math.pow(progress, EASE_POWER);
        return 1 - Math.pow(1 - progress, EASE_POWER);
    }

    private Vec3 getCurvePos(Vec3 curvePoint, double progress) {
        double left = 1 - progress;
        return from.scale(left * left).add(curvePoint.scale(2 * left * progress)).add(to.scale(progress * progress));
    }

    static void spawnTrail(ServerLevel level, Vec3 pos, boolean bright) {
        spawnParticles(level, createDust(bright ? TRAIL_YELLOW : TRAIL_ORANGE, 1.3f), pos, 2, 0.08, 0);
        spawnParticles(level, ParticleTypes.END_ROD, pos, 1, 0.05, 0.005);
    }
}
