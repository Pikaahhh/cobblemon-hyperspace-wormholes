package dev.hyperspacewormholes.wormholes.client.burnssky;

import dev.hyperspacewormholes.wormholes.client.render.Noise;
import org.joml.Vector3f;

// The same seed always rolls the same numbers and that keeps a particle in place from frame to frame
final class Rolls {
    private long hash;

    Rolls(long seed) {
        hash = seed;
    }

    double next() {
        hash = Noise.mix(hash);
        return Noise.toFraction(hash);
    }

    Vector3f nextDirection() {
        next();
        return getLastDirection();
    }

    Vector3f getLastDirection() {
        double z = Noise.toFraction(hash) * 2 - 1;
        double angle = Noise.toFraction(Noise.mix(hash)) * Math.PI * 2;
        double ring = Math.sqrt(1 - z * z);
        return new Vector3f((float) (ring * Math.cos(angle)), (float) z, (float) (ring * Math.sin(angle)));
    }

    int[] pickColour(int[][] colours) {
        return colours[(int) (next() * colours.length)];
    }

    void shift(long by) {
        hash += by;
    }
}
