package dev.hyperspacewormholes.wormholes.client;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Holds the camera back as a ride flies into a wormhole. */
public final class WarpEntryCamera {
    public static final float FURTHER = 1.6f;
    static final int LEAD_TICKS = 5;
    private static final float PULLED_TICKS = 6.5f;
    private static final float CENTRING = 0.45f;
    private static final float SINKING = 0.85f;
    private static final int RELEASE_TICKS = 20;
    private static final int MISSED_TICKS = 10;
    private static final float COAST_TICKS = 0.9f;
    private static final float COAST = 1.6f;
    private static final float RETURN_TICKS = 8f;

    private static boolean pulling, entered, returning;
    private static float pullFrom, pullTicks, touchDue, enteredAt, returnAt;
    private static double entryProgress;
    private static float holeX, holeY, entryX, entryY, entrySpeed, entryVelX, entryVelY, coastTicks;

    private WarpEntryCamera() {}

    static void reset() {
        pulling = entered = returning = false;
    }

    static void tick(float time, boolean whitingOut) {
        if (!pulling) return;
        if (returning) {
            if (time - returnAt > RETURN_TICKS) reset();
            return;
        }
        boolean overdue = entered ? !whitingOut && time - enteredAt > RELEASE_TICKS : time - touchDue > MISSED_TICKS;
        if (overdue) {
            returning = true;
            returnAt = time;
        }
    }

    static void approach(float time, float touch) {
        if (!pulling) pull(time, touch);
    }

    private static void pull(float time, float touch) {
        pulling = true;
        pullFrom = time;
        touchDue = touch;
        pullTicks = touch + PULLED_TICKS - time;
    }

    static void enter(float time, float atX, float atY, double progress, float offX, float offY, float speed, float velX,
                      float velY) {
        if (entered) return;
        if (!pulling) pull(time, time);
        entered = true;
        enteredAt = time;
        holeX = atX;
        holeY = atY;
        entryProgress = progress;
        entryX = offX;
        entryY = offY;
        entrySpeed = speed;
        entryVelX = velX;
        entryVelY = velY;
        coastTicks = Math.min(COAST_TICKS, COAST / Math.max(speed, 0.1f));
    }

    private static float coast(float since) {
        float t = since / coastTicks;
        return coastTicks * (2 - (2 + t) * (float) Math.exp(-t));
    }

    private static float easeToHole(float to, float from, float vel, float since) {
        return to + (from - to + (vel + CENTRING * (from - to)) * since) * (float) Math.exp(-CENTRING * since);
    }

    private static float returnFade(float time) {
        if (!returning) return 1f;
        float t = Mth.clamp((time - returnAt) / RETURN_TICKS, 0f, 1f);
        return 1 - t * t * t * (10 - t * (15 - 6 * t));
    }

    private static float pullAmount(float time) {
        float t = Mth.clamp((time - pullFrom) / pullTicks, 0f, 1f);
        return t * t * t * (10 - t * (15 - 6 * t));
    }

    private static float pullDistance(float time) {
        return (FURTHER - 1) * RideCamera.distance() * pullAmount(time);
    }

    private static float sinkDistance(float time) {
        return SINKING * RideCamera.above(FURTHER) * pullAmount(time);
    }

    private static boolean hasEntered(float time) {
        return entered && time >= enteredAt;
    }

    public static float heldBack(float partialTick) {
        if (!pulling || !RideClient.isActive()) return 0f;
        float time = RideClient.time(partialTick), back = pullDistance(time);
        if (hasEntered(time)) {
            back += (float) Math.max(0, RideClient.progress(partialTick) - entryProgress - entrySpeed * coast(time - enteredAt));
        }
        return returnFade(time) * back;
    }

    public static Vec3 offset(float partialTick) {
        if (!pulling || !RideClient.isActive()) return Vec3.ZERO;
        float time = RideClient.time(partialTick), back = heldBack(partialTick);
        float fade = returnFade(time), down = fade * sinkDistance(time);
        if (!hasEntered(time)) return new Vec3(0, -down, -back);
        float since = time - enteredAt;
        return new Vec3(fade * (easeToHole(holeX, entryX, entryVelX, since) - RideClient.offX(partialTick)),
                fade * (easeToHole(holeY, entryY, entryVelY, since) - RideClient.offY(partialTick)) - down, -back);
    }
}
