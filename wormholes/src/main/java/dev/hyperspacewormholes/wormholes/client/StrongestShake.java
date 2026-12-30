package dev.hyperspacewormholes.wormholes.client;

import dev.hyperspacewormholes.wormholes.client.render.Noise;
import org.jetbrains.annotations.Nullable;

public final class StrongestShake {
    private static final float RATE = 0.12f;
    // Up and down would match left and right if they read the same spot of the noise
    private static final double PITCH_SHIFT = 17.3;

    private float strength;
    private float rate;
    private long yawSeed;
    private long pitchSeed;

    public void add(float strength, float rate, long yawSeed, long pitchSeed) {
        if (strength <= this.strength) return;
        this.strength = strength;
        this.rate = rate;
        this.yawSeed = yawSeed;
        this.pitchSeed = pitchSeed;
    }

    public @Nullable float[] getTurn(double time, float degreesPerStrength) {
        if (strength <= 0) return null;
        double t = time * rate * RATE;
        float degrees = strength * degreesPerStrength;
        double yaw = Noise.at(t, yawSeed) * degrees;
        double pitch = Noise.at(t + PITCH_SHIFT, pitchSeed) * degrees;
        return new float[]{(float) yaw, (float) pitch};
    }
}
