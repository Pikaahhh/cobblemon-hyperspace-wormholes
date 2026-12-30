package dev.hyperspacewormholes.wormholes.client.render;

import dev.hyperspacewormholes.wormholes.ride.WormholeKind;

record ClosingColours(float[] arms, float[] swirl, float[] ball, float[] ring, float[] spikes, float[] shell) {
    static final ClosingColours MOON = new ClosingColours(
            new float[]{0.06f, 0.14f, 1f},
            new float[]{0.62f, 0.80f, 1f},
            new float[]{0.25f, 0.85f, 1f},
            new float[]{0.80f, 0.45f, 1f},
            new float[]{1f, 0.10f, 0.55f},
            new float[]{0.30f, 0.45f, 1f});
    static final ClosingColours SUN = new ClosingColours(
            new float[]{1f, 0.26f, 0.03f},
            new float[]{1f, 0.86f, 0.52f},
            new float[]{1f, 0.80f, 0.20f},
            new float[]{1f, 0.32f, 0.12f},
            new float[]{1f, 0.12f, 0.05f},
            new float[]{1f, 0.50f, 0.10f});
    private static final int PARTS = 6;

    static ClosingColours of(WormholeKind type, boolean rainbow, float time) {
        return new ClosingColours(
                getPart(type, rainbow, time, 0, -0.5f),
                getPart(type, rainbow, time, 1, 0.6f),
                getPart(type, rainbow, time, 2, 0.3f),
                getPart(type, rainbow, time, 3, 0.15f),
                getPart(type, rainbow, time, 4, -0.2f),
                getPart(type, rainbow, time, 5, 0.1f));
    }

    // white is how much whiter the part is than the Wormhole, or how much deeper if it's below 0
    private static float[] getPart(WormholeKind type, boolean rainbow, float time, int part, float white) {
        float[] rgb = type.getColour();
        if (rainbow) rgb = WormholeVisual.getRainbowColour(time, (float) part / PARTS);
        if (white >= 0) return Draw.whiten(rgb, white);
        float grey = Math.min(rgb[0], Math.min(rgb[1], rgb[2])) * -white;
        return new float[]{rgb[0] - grey, rgb[1] - grey, rgb[2] - grey};
    }
}
