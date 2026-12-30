package dev.hyperspacewormholes.wormholes.client.render;

import dev.hyperspacewormholes.wormholes.client.SmoothCurve;
import org.apache.commons.lang3.ArrayUtils;

// How big and how bright each part of the light is while a Wormhole closes, in the order they show up.
// Every curve is pairs of a frame and the value to have by then
final class ClosingCurves {
    record Part(SmoothCurve size, SmoothCurve light) {}

    static final float LAST_FRAME = 52;

    static final Part HOLE = new Part(
            new SmoothCurve(0, 1, 5, 0.85f, 11, 0.5f, 14, 0.25f),
            new SmoothCurve(11, 1, 14, 0));
    static final Part FIRST_GLOW = new Part(
            new SmoothCurve(0, 0.5f, 10, 0.75f, 13, 1.4f, 15, 1.3f),
            new SmoothCurve(0, 0, 3, 0.25f, 10, 0.6f, 12.5f, 0.8f, 15, 0));

    private static final SmoothCurve SPREAD = new SmoothCurve(31, 1, 41, 0.35f);
    static final Part ARMS = new Part(SPREAD, new SmoothCurve(
            0, 0, 3, 0.1f, 9, 1, 17, 1, 22, 0.5f, 32, 0.25f, 39, 0));
    static final Part SWIRL = new Part(SPREAD, new SmoothCurve(17, 0, 19, 1, 31, 1, 40, 0));
    static final SmoothCurve DASH_LIGHT = new SmoothCurve(2, 0, 7, 1, 34, 1, 39, 0);

    static final Part STAR = new Part(
            new SmoothCurve(10.5f, 0.3f, 13, 1.45f, 14.5f, 1.3f, 16, 1.2f),
            new SmoothCurve(10.5f, 0, 12.5f, 1, 13.6f, 1, 15.5f, 0));
    static final Part BALL = new Part(
            new SmoothCurve(12.5f, 0.7f, 14, 1.05f, 15, 1.17f, 16, 1.26f, 17, 1.35f, 18.5f, 1.42f),
            new SmoothCurve(12.5f, 0, 14, 1, 17.6f, 1, 19, 0));
    static final Part FIRST_SHELL = new Part(
            new SmoothCurve(14.5f, 1.2f, 15, 1.4f, 16, 2.1f, 17, 3.05f, 18, 3.8f, 19, 4.2f),
            new SmoothCurve(14.5f, 0, 15.5f, 0.5f, 18, 0.35f, 19.5f, 0));
    static final Part SECOND_SHELL = new Part(
            new SmoothCurve(15.5f, 1.2f, 16, 1.4f, 17, 2.1f, 18, 3.05f, 19, 3.6f),
            new SmoothCurve(15.5f, 0, 16.5f, 0.6f, 18, 0.45f, 19.5f, 0));
    static final Part SPIKES = new Part(
            new SmoothCurve(13, 0.55f, 15, 1, 16, 1.2f, 17, 1.45f, 19, 1.85f),
            new SmoothCurve(13, 0, 14.6f, 1, 18, 1, 20, 0));

    static final Part RAYS = new Part(
            new SmoothCurve(18, 2, 20, 2.6f, 24, 4.8f, 30, 5.4f),
            new SmoothCurve(18, 0, 20.5f, 0.9f, 25, 0.75f, 31, 0));
    static final Part RING = new Part(
            new SmoothCurve(18, 1.26f, 23, 1.33f, 26, 1.47f, 29, 1.65f, 32, 1.72f, 40, 1.8f),
            new SmoothCurve(18, 0, 19.5f, 1, 26, 1, 29, 0.75f, 32, 0.4f, 38, 0));
    static final SmoothCurve RING_WHITE = new SmoothCurve(22, 0.8f, 28, 0);
    static final SmoothCurve RING_INSIDE_LIGHT = new SmoothCurve(22, 0.8f, 30, 0);
    static final SmoothCurve LUMPS_LIGHT = new SmoothCurve(18, 0.8f, 25, 0.64f, 30, 0.4f, 34, 0);

    private static final float[] CORE_UNTIL_32 = {
            11, 0.3f, 13, 0.62f, 14.5f, 0.45f, 17, 0.5f, 18, 1, 19, 1.25f, 20, 1.15f, 21.5f, 0.8f, 23, 0.55f,
            29, 0.48f, 32, 0.4f};
    private static final SmoothCurve CORE_LIGHT = new SmoothCurve(11, 0, 13, 1, 43, 1, 46, 0);
    static final Part CORE = new Part(new SmoothCurve(ArrayUtils.addAll(CORE_UNTIL_32,
            37, 0.33f, 40, 0.28f, 42, 0.22f, 43, 0.17f, 46, 0.03f)), CORE_LIGHT);
    static final Part RIDE_CORE = new Part(new SmoothCurve(ArrayUtils.addAll(CORE_UNTIL_32,
            WarpWhite.SWELLS_FROM, 0.32f)), CORE_LIGHT);
    static final Part CORE_GLOW = new Part(
            new SmoothCurve(17, 1.9f, 28, 2.8f),
            new SmoothCurve(13, 0.4f, 18, 0.9f));
    static final Part SPARKS = new Part(
            new SmoothCurve(40, 0.4f, 42, 0.6f, 50, 2.4f),
            new SmoothCurve(40, 0, 43, 1, 47, 1, 51, 0));

    static final SmoothCurve WORLD_FLASH_LIGHT = new SmoothCurve(
            17, 0, 18, 1, 19, 0.99f, 20, 0.9f, 21, 0.78f, 22, 0.66f, 23, 0.54f, 24, 0.41f, 25, 0.36f, 26, 0.31f,
            27, 0.26f, 28, 0.22f, 29, 0.17f, 30, 0.13f, 31, 0.08f, 33, 0);
    // The size goes from 0 at the core to 1 in the corners of the screen
    static final Part RIDE_FLASH = new Part(
            new SmoothCurve(16, 0, 16.8f, 0.07f, 17.5f, 0.36f, 18.1f, 1, 18.9f, 1, 20, 0.62f, 21.5f, 0.34f,
                    23, 0.18f, 26, 0.06f, 31, 0),
            new SmoothCurve(16, 0, 16.9f, 1, 20.5f, 1, 21.5f, 0.9f, 23, 0.6f, 26, 0.26f, 31, 0));
}
