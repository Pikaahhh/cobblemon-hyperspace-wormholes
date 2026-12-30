package dev.hyperspacewormholes.wormholes.client;

// Where you were and how you moved when you flew into a Wormhole, and how you slow down inside of it
record WarpEntry(int hole, float time, double progress, float speed, Spring x, Spring y, Spring roll) {
    static final int LET_GO_TICKS = 20;
    private static final float SLOW_TICKS = 1.8f;
    private static final float CENTRING = 0.6f;
    private static final float LEVELLING = 0.35f;

    // Critically damped, it settles on the target instead of swinging around it
    record Spring(float target, float from, float velocity) {
        float at(float pull, float ticks) {
            float off = from - target;
            return target + (off + (velocity + pull * off) * ticks) * exp(-pull * ticks);
        }
    }

    float getTicksSince(float now) {
        return Math.max(0, now - time);
    }

    double getProgress(float now) {
        return progress + speed * SLOW_TICKS * getCoast(getTicksSince(now) / SLOW_TICKS);
    }

    float getSpeed(float now) {
        float t = getTicksSince(now) / SLOW_TICKS;
        return speed * (1 + t) * exp(-t);
    }

    float getOffX(float now) {
        return x.at(CENTRING, getTicksSince(now));
    }

    float getOffY(float now) {
        return y.at(CENTRING, getTicksSince(now));
    }

    float getRoll(float now) {
        return roll.at(LEVELLING, getTicksSince(now));
    }

    // How far you get when the speed runs out over time. It's the integral of (1 + t) * e^-t
    static float getCoast(float t) {
        return 2 - (2 + t) * exp(-t);
    }

    static float exp(float v) {
        return (float) Math.exp(v);
    }
}
