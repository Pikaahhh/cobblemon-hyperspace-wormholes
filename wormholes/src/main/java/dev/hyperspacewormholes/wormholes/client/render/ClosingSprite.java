package dev.hyperspacewormholes.wormholes.client.render;

record ClosingSprite(int x, int y, int size) {
    static final ClosingSprite ARMS = new ClosingSprite(0, 0, 144);
    static final ClosingSprite SWIRL = new ClosingSprite(145, 0, 144);
    static final ClosingSprite RAYS = new ClosingSprite(290, 0, 160);
    static final ClosingSprite STAR = new ClosingSprite(0, 234, 64);
    static final ClosingSprite RING = new ClosingSprite(65, 234, 80);
    static final ClosingSprite DISC = new ClosingSprite(146, 234, 16);
    static final ClosingSprite SHELL = new ClosingSprite(163, 234, 64);
    static final ClosingSprite GLOW = new ClosingSprite(228, 234, 48);
    static final ClosingSprite DOT = new ClosingSprite(277, 234, 4);
    static final ClosingSprite[] SPIKES = {
            new ClosingSprite(0, 161, 72), new ClosingSprite(73, 161, 72), new ClosingSprite(146, 161, 72)};
    static final ClosingSprite[] LUMPS = {
            new ClosingSprite(219, 161, 72), new ClosingSprite(292, 161, 72),
            new ClosingSprite(365, 161, 72), new ClosingSprite(438, 161, 72)};
    private static final float TEXTURE_SIZE = 512;
    // Right on the edge the next sprite shows through
    private static final float INSET = 0.02f;

    float u0() {
        return (x + INSET) / TEXTURE_SIZE;
    }

    float v0() {
        return (y + INSET) / TEXTURE_SIZE;
    }

    float u1() {
        return (x + size - INSET) / TEXTURE_SIZE;
    }

    float v1() {
        return (y + size - INSET) / TEXTURE_SIZE;
    }
}
