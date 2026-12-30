package dev.hyperspacewormholes.wormholes.ride;

public final class Stamina {
    public static final int SECTIONS = 18;
    public static final int DRAIN_INTERVAL_TICKS = 100;
    private double halves = SECTIONS * 2;
    private int rings;

    public void tick(int rideTick) {
        if (rideTick % DRAIN_INTERVAL_TICKS == 0) halves = Math.max(0, halves - 2 * getSpeed());
    }

    public void collectRing() {
        rings++;
        if (halves > 0) halves = Math.min(SECTIONS * 2, halves + 2);
    }

    private double getSpeed() {
        return 1 + rings * 0.03;
    }

    public float getSpeedFactor() {
        return (float) getSpeed();
    }

    public int getHalfSections() {
        return (int) Math.ceil(halves);
    }

    public boolean isExhausted() {
        return halves <= 0;
    }
}
