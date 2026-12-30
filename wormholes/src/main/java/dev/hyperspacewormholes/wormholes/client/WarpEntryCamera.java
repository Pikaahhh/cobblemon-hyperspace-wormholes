package dev.hyperspacewormholes.wormholes.client;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

// Backs away and sinks a bit before you fly into a Wormhole, and comes back if you don't go through it
public final class WarpEntryCamera {
    static final int LEAD_TICKS = 5;
    private static final float MAX_DISTANCE_SCALE = 1.6f;
    private static final float PULLED_TICKS = 6.5f;
    private static final float CENTRING = 0.45f;
    private static final float SINKING = 0.85f;
    private static final float COAST_TICKS = 0.9f;
    private static final float COAST_DISTANCE = 1.6f;
    private static final float RETURN_TICKS = 8f;
    private static final int MISSED_TICKS = 10;

    private static boolean pulling;
    private static boolean returning;
    private static float pullFrom;
    private static float pullTicks;
    private static float entryDueAt;
    private static float returnAt;
    private static @Nullable WarpEntry entry;

    static void reset() {
        pulling = false;
        returning = false;
        entry = null;
    }

    static void tick(float time, boolean whitingOut) {
        if (!pulling) return;
        if (returning) {
            if (time - returnAt > RETURN_TICKS) reset();
        } else if (shouldReturn(time, whitingOut)) {
            returning = true;
            returnAt = time;
        }
    }

    private static boolean shouldReturn(float time, boolean whitingOut) {
        if (entry == null) return time - entryDueAt > MISSED_TICKS;
        return !whitingOut && time - entry.time() > WarpEntry.LET_GO_TICKS;
    }

    static void approach(float time, float dueAt) {
        if (pulling) return;
        pulling = true;
        pullFrom = time;
        entryDueAt = dueAt;
        pullTicks = dueAt + PULLED_TICKS - time;
    }

    static void enter(WarpEntry newEntry) {
        if (entry != null) return;
        approach(newEntry.time(), newEntry.time());
        entry = newEntry;
    }

    private static float getCoast(float since) {
        float ticks = Math.min(COAST_TICKS, COAST_DISTANCE / Math.max(entry.speed(), 0.1f));
        return ticks * WarpEntry.getCoast(since / ticks);
    }

    private static float ease(float x) {
        float t = Mth.clamp(x, 0f, 1f);
        return t * t * t * (10 - t * (15 - 6 * t));
    }

    private static float getReturnFade(float time) {
        if (returning) return 1 - ease((time - returnAt) / RETURN_TICKS);
        return 1f;
    }

    private static float getPullAmount(float time) {
        return ease((time - pullFrom) / pullTicks);
    }

    private static boolean hasEntered(float time) {
        return entry != null && time >= entry.time();
    }

    public static float getHeldBack(float partialTick) {
        if (!pulling) return 0f;
        float time = RideClient.getTime(partialTick);
        float back = (MAX_DISTANCE_SCALE - 1) * RideCamera.getDistance() * getPullAmount(time);
        if (hasEntered(time)) {
            double past = RideClient.getProgress(partialTick) - entry.progress();
            back += (float) Math.max(0, past - entry.speed() * getCoast(time - entry.time()));
        }
        return getReturnFade(time) * back;
    }

    public static Vec3 getOffset(float partialTick) {
        if (!pulling) return Vec3.ZERO;
        float time = RideClient.getTime(partialTick);
        float back = getHeldBack(partialTick);
        float fade = getReturnFade(time);
        float down = fade * (SINKING * RideCamera.getHeight(MAX_DISTANCE_SCALE) * getPullAmount(time));
        if (!hasEntered(time)) return new Vec3(0, -down, -back);

        float since = time - entry.time();
        float x = entry.x().at(CENTRING, since);
        float y = entry.y().at(CENTRING, since);
        float across = fade * (x - RideClient.getOffX(partialTick));
        float up = fade * (y - RideClient.getOffY(partialTick)) - down;
        return new Vec3(across, up, -back);
    }
}
