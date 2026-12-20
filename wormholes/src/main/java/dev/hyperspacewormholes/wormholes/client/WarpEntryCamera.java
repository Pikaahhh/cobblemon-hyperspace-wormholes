package dev.hyperspacewormholes.wormholes.client;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Stops the camera following as the ride flies into a wormhole, like in Ultra Sun and Ultra Moon. If the ride
 * isn't whited out within RELEASE_TICKS it goes back to following.
 */
public final class WarpEntryCamera {
    /** How far back the close is seen from, as a multiple of the ride's distance. */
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

    /** Call once a ride tick, after the ride has moved. */
    static void tick(float time, boolean whitingOut) {
        if (!pulling) return;
        if (returning) {
            if (time - returnAt > RETURN_TICKS) reset();
        } else if (entered ? !whitingOut && time - enteredAt > RELEASE_TICKS : time - touchDue > MISSED_TICKS) {
            returning = true;
            returnAt = time;
        }
    }

    /** The ride can't miss the wormhole ahead any more. touch is when it gets there. */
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

    /** Eases to rest from the speed at the touch. */
    private static float coast(float since) {
        float t = since / coastTicks;
        return coastTicks * (2 - (2 + t) * (float) Math.exp(-t));
    }

    private static float across(float to, float from, float vel, float since) {
        return to + (from - to + (vel + CENTRING * (from - to)) * since) * (float) Math.exp(-CENTRING * since);
    }

    /** From 1 down to 0 as it goes back to following. */
    private static float kept(float time) {
        if (!returning) return 1f;
        float t = Mth.clamp((time - returnAt) / RETURN_TICKS, 0f, 1f);
        return 1 - t * t * t * (10 - t * (15 - 6 * t));
    }

    private static float drawn(float time) {
        float t = Mth.clamp((time - pullFrom) / pullTicks, 0f, 1f);
        return t * t * t * (10 - t * (15 - 6 * t));
    }

    private static float drawnBack(float time) {
        return (FURTHER - 1) * RideCamera.distance() * drawn(time);
    }

    private static float sunk(float time) {
        return SINKING * RideCamera.above(FURTHER) * drawn(time);
    }

    private static boolean held(float time) {
        return entered && time >= enteredAt;
    }

    public static float heldBack(float partialTick) {
        if (!pulling || !RideClient.isActive()) return 0f;
        float time = RideClient.time(partialTick), back = drawnBack(time);
        if (held(time)) {
            back += (float) Math.max(0, RideClient.progress(partialTick) - entryProgress - entrySpeed * coast(time - enteredAt));
        }
        return kept(time) * back;
    }

    /** In blocks, from its usual place. */
    public static Vec3 offset(float partialTick) {
        if (!pulling || !RideClient.isActive()) return Vec3.ZERO;
        float time = RideClient.time(partialTick), back = heldBack(partialTick);
        float kept = kept(time), down = kept * sunk(time);
        if (!held(time)) return new Vec3(0, -down, -back);
        float since = time - enteredAt;
        return new Vec3(kept * (across(holeX, entryX, entryVelX, since) - RideClient.offX(partialTick)),
                kept * (across(holeY, entryY, entryVelY, since) - RideClient.offY(partialTick)) - down, -back);
    }
}
