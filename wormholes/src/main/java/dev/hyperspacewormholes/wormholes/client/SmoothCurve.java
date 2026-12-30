package dev.hyperspacewormholes.wormholes.client;

import net.minecraft.util.Mth;

// Never overshoots its points
public final class SmoothCurve {
    private final float[] x, y;
    private final float[] slope;

    public SmoothCurve(float... points) {
        int n = points.length / 2;
        x = new float[n];
        y = new float[n];
        slope = new float[n];
        for (int i = 0; i < n; i++) {
            x[i] = points[2 * i];
            y[i] = points[2 * i + 1];
        }
        for (int i = 1; i < n - 1; i++) {
            float before = x[i] - x[i - 1];
            float after = x[i + 1] - x[i];
            float in = (y[i] - y[i - 1]) / before;
            float out = (y[i + 1] - y[i]) / after;
            if (in * out <= 0) continue;
            float a = 2 * after + before;
            float b = after + 2 * before;
            slope[i] = (a + b) / (a / in + b / out);
        }
    }

    public float at(float value) {
        int last = x.length - 1;
        if (value <= x[0]) return y[0];
        if (value >= x[last]) return y[last];
        int i = 0;
        while (value > x[i + 1]) i++;
        float width = x[i + 1] - x[i];
        float t = (value - x[i]) / width;
        float u = 1 - t;
        return u * u * ((1 + 2 * t) * y[i] + t * width * slope[i])
                + t * t * ((3 - 2 * t) * y[i + 1] - u * width * slope[i + 1]);
    }

    public static float ease(float x) {
        float t = Mth.clamp(x, 0f, 1f);
        return t * t * (3 - 2 * t);
    }
}
