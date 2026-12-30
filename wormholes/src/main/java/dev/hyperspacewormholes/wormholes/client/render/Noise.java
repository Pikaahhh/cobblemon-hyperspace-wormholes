package dev.hyperspacewormholes.wormholes.client.render;

import dev.hyperspacewormholes.wormholes.zmove.BurnsSkyTimeline;
import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.RandomSupport;

public final class Noise {
    public static long mix(long seed) {
        return RandomSupport.mixStafford13(seed);
    }

    public static double toFraction(long hash) {
        return (hash >>> 11) * 0x1.0p-53;
    }

    public static double at(double t, long seed) {
        long i = (long) Math.floor(t);
        double from = toFraction(mix(seed + i)) * 2 - 1;
        double to = toFraction(mix(seed + i + 1)) * 2 - 1;
        return Mth.lerp(BurnsSkyTimeline.smooth(t - i), from, to);
    }
}
