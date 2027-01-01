package dev.hyperspacewormholes.wormholes.client;

import net.minecraft.util.Mth;
import org.joml.Vector2f;

// 0 hangs straight down and 1 streams out behind. The further down the chain, the later they follow
final class RiderSwing {
    private static final float[] STIFFNESS = {4.6f, 4f, 3.4f, 2.9f};
    private static final float[] KEEP_UP = {0.97f, 0.95f, 0.85f, 0.72f};
    private static final float DAMPING = 0.38f, MAX = 1.06f;
    private static final float SPEED_UP_SECONDS = 0.9f, SLOW_DOWN_SECONDS = 0.7f;
    private static final float TURN_LAG = 0.14f;
    private static final float MAX_TRAIL = 30;
    private static final float STEP = 0.005f;

    private final float[] amounts = new float[STIFFNESS.length];
    private final float[] speeds = new float[STIFFNESS.length];
    private final Vector2f[] trails = {new Vector2f(), new Vector2f(), new Vector2f(), new Vector2f()};
    private final Vector2f[] trailSpeeds = {new Vector2f(), new Vector2f(), new Vector2f(), new Vector2f()};
    private float moving;

    float get(int rider) {
        return amounts[rider];
    }

    Vector2f getTrail(int rider) {
        return trails[rider];
    }

    void update(float target, float seconds) {
        for (float left = seconds; left > 0; left -= STEP) step(target, Math.min(left, STEP));
    }

    void trailBehind(Vector2f turning, Vector2f drift, float seconds) {
        for (int i = 0; i < trails.length; i++) {
            float lag = TURN_LAG * (i + 1);
            float right = Mth.clamp(turning.x * lag - drift.x, -MAX_TRAIL, MAX_TRAIL);
            float up = Mth.clamp(turning.y * lag - drift.y, -MAX_TRAIL, MAX_TRAIL);
            float pull = STIFFNESS[i] * STIFFNESS[i], drag = 2 * DAMPING * STIFFNESS[i];
            for (float left = seconds; left > 0; left -= STEP) {
                float time = Math.min(left, STEP);
                Vector2f speed = trailSpeeds[i];
                speed.add((pull * (right - trails[i].x) - drag * speed.x) * time, (pull * (up - trails[i].y) - drag * speed.y) * time);
                trails[i].add(speed.x * time, speed.y * time);
            }
        }
    }

    private void step(float target, float seconds) {
        moving += Mth.clamp(target - moving, -seconds / SLOW_DOWN_SECONDS, seconds / SPEED_UP_SECONDS);
        float speed = SmoothCurve.ease(moving);
        float ahead = speed;
        for (int i = 0; i < amounts.length; i++) {
            float goal = (ahead + speed) / 2;
            ahead = amounts[i];
            speeds[i] += (STIFFNESS[i] * STIFFNESS[i] * (goal - amounts[i]) - 2 * DAMPING * STIFFNESS[i] * speeds[i]) * seconds;
            amounts[i] += speeds[i] * seconds;

            float least = SmoothCurve.ease(speed) * KEEP_UP[i];
            if (amounts[i] < least) {
                amounts[i] = least;
                speeds[i] = Math.max(speeds[i], 0);
            }
            if (amounts[i] <= 0) {
                amounts[i] = 0;
                if (speeds[i] < 0) speeds[i] *= -0.3f;
            } else if (amounts[i] > MAX) {
                amounts[i] = MAX;
                speeds[i] *= -0.2f;
            }
        }
    }
}
