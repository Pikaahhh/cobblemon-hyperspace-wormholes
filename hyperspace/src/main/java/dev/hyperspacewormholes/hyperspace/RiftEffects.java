package dev.hyperspacewormholes.hyperspace;

import net.minecraft.util.Mth;

// Frames in here are the game's own ones, 30 a second. Keys are {frame, size}, and GATE_COLOURS has how much of
// GATE_COLOUR_FRAMES has passed and then red, green and blue
record RiftEffects(RiftCanvas canvas, float time, float now, int seed) {
    private static final float FRAMES_PER_TICK = 1.5f;
    private static final float DISTORTION_WAVE_FRAME = 50;
    private static final float PORTAL_WAVE_FRAME = 26;
    private static final float GATE_OPENS_FRAME = 67;
    private static final float WAVE_FRAMES = 60;
    private static final int WAVE_START_RADIUS = 2, WAVE_GROWTH = 30;
    private static final float GATE_COLOUR_FRAMES = 180;
    private static final float[][] GROW_KEYS = {{0, 0.3f}, {25, 1}};
    private static final float[][] HOLE_KEYS = {{0, 1}, {26, 1}, {34, 1.56f}, {46, 1.1f}, {70, 0.87f}, {74, 2.21f}, {91, 3f}, {122, 3.2f}};
    private static final float[][] GATE_COLOURS = {{0, 1, 0.278f, 0.792f}, {0.18f, 1, 0.835f, 1}, {0.31f, 1, 1, 1}};

    private static final float DISTORTION_SIZE = 14;
    private static final float PORTAL_SIZE = 14.4f;
    static final int MAX_HOLE_SIZE = 46;
    private static final int MAX_GATE_RADIUS = 24;
    private static final int RGB_ROWS = 12;
    private static final float DISTORTION_SHRINK_TICKS = 40;

    private static final float RING_ALPHA = 0.85f;
    private static final float DISTORTION_RGB_ALPHA = 0.3f, PORTAL_RGB_ALPHA = 0.45f, UNSTABLE_RGB_ALPHA = 0.85f;

    private static final float SPARK_FADE_IN = 0.2f;
    private static final float MIN_SPARK_STRENGTH = 0.3f, BIG_SPARK_STRENGTH = 0.45f;
    private static final float SPARK_DRIFT = 0.35f;
    private static final int FAR_SPARK_DISTANCE = 12;

    // Bigger is further out from the wall, so they don't flicker
    private static final float RGB_DEPTH = 0.01f, GLOW_DEPTH = 0.015f, RING_DEPTH = 0.02f;
    private static final float SPARK_DEPTH = 0.025f, POINT_DEPTH = 0.03f;

    private static final float[] WHITE_TINT = {1, 1, 1};
    private static final float[] MINT_TINT = {0.5f, 1, 0.71f};
    private static final float[] PINK_TINT = {1, 0.5f, 0.85f};
    private static final float[][] RGB_TINTS = {{1, 0, 0}, {0.02f, 1, 0}, {0, 0.04f, 1}};
    private static final float[][] SPARK_COLOURS = {{1, 0, 0}, {0, 0.83f, 0}, {0, 0, 1},
            {1, 0.47f, 0.47f}, {0.47f, 1, 0.47f}, {0.47f, 0.55f, 1}};

    void drawDistortion(float ticksLeft, boolean stirred) {
        float frame = time * FRAMES_PER_TICK;
        float fade = Mth.clamp(ticksLeft / Rift.FADE_TICKS, 0, 1);
        float shrink = Mth.clamp(ticksLeft / DISTORTION_SHRINK_TICKS, 0, 1);
        int diameter = roundToEven(DISTORTION_SIZE * lerp(GROW_KEYS, frame, 1) * shrink);
        if (stirred && (int) (time / 4) % 2 == 0) diameter += 2;
        float ringAlpha = RING_ALPHA * Mth.clamp(frame / 30, 0, 1) * fade;
        float rgbAlpha = DISTORTION_RGB_ALPHA * Mth.clamp(frame / 60, 0, 1) * fade;
        drawHole(diameter, fade, ringAlpha, WHITE_TINT, rgbAlpha, 1);
        drawWave((frame - DISTORTION_WAVE_FRAME) / WAVE_FRAMES, 0.6f, fade, MINT_TINT);
        drawSparks(stirred ? 14 : 8, Math.max(diameter / 2f + 3, 8), Mth.clamp((frame - DISTORTION_WAVE_FRAME) / 20, 0, 1) * fade, 4);
    }

    void drawPortal(float closingTicks, boolean unstable, float size) {
        float frame = time * FRAMES_PER_TICK;
        float closed = Mth.clamp(closingTicks / Rift.CLOSING_TICKS, 0, 1);
        float fade = 1 - closed;
        int fullSize = Math.min(MAX_HOLE_SIZE, roundToEven(PORTAL_SIZE * lerp(HOLE_KEYS, frame, 1) * size));
        int diameter = roundToEven(fullSize * (1 - closed * closed));
        float radius = diameter / 2f;
        float ringAlpha = RING_ALPHA * fade;
        float rgbAlpha = PORTAL_RGB_ALPHA * fade;

        float[] tint = WHITE_TINT;
        boolean isOpen = frame >= GATE_OPENS_FRAME;
        if (isOpen) {
            float progress = (frame - GATE_OPENS_FRAME) / GATE_COLOUR_FRAMES;
            tint = new float[]{lerp(GATE_COLOURS, progress, 1), lerp(GATE_COLOURS, progress, 2), lerp(GATE_COLOURS, progress, 3)};
            ringAlpha = fade;
        }

        int wobble = Math.max(1, Math.round(radius / 8));
        if (unstable) {
            if (hash(seed, (int) (now / 3), 11, 0) < 0.2f) {
                fade *= 0.5f;
                ringAlpha *= 0.5f;
            }
            rgbAlpha = Math.min(1, UNSTABLE_RGB_ALPHA * fade);
            wobble = Math.max(2, Math.round(radius / 4));
        }

        drawHole(diameter, fade, ringAlpha, tint, rgbAlpha, wobble);
        drawWave((frame - PORTAL_WAVE_FRAME) / WAVE_FRAMES, 0.7f, fade, PINK_TINT);
        if (isOpen) drawSparks(40, Math.max(radius - 2, 12), fade, 2);
        else drawSparks(8, Math.max(radius + 3, 8), fade, 4);
    }

    private void drawHole(int diameter, float fade, float ringAlpha, float[] tint, float rgbAlpha, int wobble) {
        if (diameter < 2) return;
        int holeColumn = RiftCanvas.HOLE.getColumn(now, 30, 0);
        int holeRow = Math.min(MAX_HOLE_SIZE, diameter) / 2 - 1;
        canvas.drawCell(RiftCanvas.HOLE, holeColumn, holeRow, 0, 0, 0, WHITE_TINT, fade);

        int rgbRow = Mth.clamp(Math.round((diameter + 2 - 8) / 4f), 0, RGB_ROWS - 1);
        for (int i = 0; i < RGB_TINTS.length; i++) {
            float angle = now * 0.05f + i * 2.094f;
            int dx = Math.round(Mth.cos(angle) * wobble), dy = Math.round(Mth.sin(angle) * wobble);
            int column = RiftCanvas.RGB.getColumn(now, 4, i * 3);
            canvas.drawCell(RiftCanvas.RGB, column, rgbRow, dx, dy, RGB_DEPTH, RGB_TINTS[i], rgbAlpha);
        }

        canvas.drawCell(RiftCanvas.HOLE_GLOW, holeColumn, holeRow, 0, 0, GLOW_DEPTH, WHITE_TINT, fade);
        int pointColumn = RiftCanvas.POINT.getColumn(now, 5, 0);
        canvas.drawCell(RiftCanvas.POINT, pointColumn, holeRow, 0, 0, POINT_DEPTH, WHITE_TINT, fade);
        int radius = diameter / 2;
        int gateRadius = Mth.clamp(radius + (radius % 2 == 1 ? 1 : 2), 2, MAX_GATE_RADIUS);
        int gateColumn = RiftCanvas.GATE.getColumn(now, 6, 0);
        canvas.drawCell(RiftCanvas.GATE, gateColumn, gateRadius / 2 - 1, 0, 0, RING_DEPTH, tint, ringAlpha);
    }

    private void drawWave(float progress, float strength, float fade, float[] tint) {
        if (progress < 0 || progress >= 1) return;
        int radius = Mth.clamp(roundToEven(WAVE_START_RADIUS + WAVE_GROWTH * progress),
                WAVE_START_RADIUS, WAVE_START_RADIUS + WAVE_GROWTH);
        canvas.drawCell(RiftCanvas.WAVE, radius / 2 - 1, 0, 0, 0, RING_DEPTH, tint, strength * (1 - progress) * fade);
    }

    private void drawSparks(int count, float radius, float alpha, int bigEvery) {
        for (int i = 0; i < count; i++) {
            float lifetime = 20 + 50 * hash(seed, i, 1, 0);
            float sparkTime = time + hash(seed, i, 2, 0) * lifetime;
            int cycle = Mth.floor(sparkTime / lifetime);
            float age = (sparkTime - cycle * lifetime) / lifetime;
            float strength = age < SPARK_FADE_IN ? age / SPARK_FADE_IN : (1 - age) / (1 - SPARK_FADE_IN);
            if (strength < MIN_SPARK_STRENGTH) continue;

            float angle = hash(seed, i, cycle, 3) * Mth.TWO_PI;
            float maxDistance = i % 3 != 0 ? radius : radius + FAR_SPARK_DISTANCE;
            float distance = Mth.sqrt(hash(seed, i, cycle, 4)) * maxDistance * (1 + SPARK_DRIFT * age);
            float[] colour = SPARK_COLOURS[(int) (hash(seed, i, cycle, 5) * 6) % 6];
            int size = i % 3 == 0 ? 3 : 2;
            if (i % bigEvery != 0 || strength <= BIG_SPARK_STRENGTH) size = 1;
            int x = Math.round(Mth.cos(angle) * distance) - size / 2;
            int y = Math.round(Mth.sin(angle) * distance) - size / 2;
            canvas.drawSquare(RiftCanvas.WHITE, x, y, size, 0, 0, 1, 1, SPARK_DEPTH, colour, alpha);
        }
    }

    private static int roundToEven(float value) {
        return Math.round(value / 2) * 2;
    }

    private static float lerp(float[][] keyframes, float frame, int index) {
        if (frame <= keyframes[0][0]) return keyframes[0][index];
        for (int i = 1; i < keyframes.length; i++) {
            float[] from = keyframes[i - 1];
            float[] to = keyframes[i];
            if (frame <= to[0]) return from[index] + (to[index] - from[index]) * (frame - from[0]) / (to[0] - from[0]);
        }
        return keyframes[keyframes.length - 1][index];
    }

    static float hash(int a, int b, int c, int d) {
        return (mix(mix(mix(mix(0, a), b), c), d) & 0xFFFFFF) / (float) 0x1000000;
    }

    private static long mix(long n, int x) {
        n = (n * 31 + x * 0x9E3779B1L + 0x632BE5ABL) & 0xFFFFFFFFL;
        n ^= n >>> 15;
        n = (n * 0x2C1B3C6DL) & 0xFFFFFFFFL;
        return n ^ n >>> 12;
    }
}
