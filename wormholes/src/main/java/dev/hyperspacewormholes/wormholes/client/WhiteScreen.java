package dev.hyperspacewormholes.wormholes.client;

import static dev.hyperspacewormholes.wormholes.client.RideClient.flash;
import static dev.hyperspacewormholes.wormholes.client.RideClient.prevFlash;
import static dev.hyperspacewormholes.wormholes.client.RideClient.whiteOutDelay;
import static dev.hyperspacewormholes.wormholes.client.RideClient.whiteOutRate;

import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundEvents;

// The white screen on the way into and out of a ride.
// A white-out waits for its delay to run out and then gets whiter by its rate every tick.
// It stays white until the ride starts or ends. That sets the rate back to 0 and lets it fade.
// After a ride isArriving keeps it fully white until the new place is loaded and drawn.
final class WhiteScreen {
    private static final float OPENING_FADE_TICKS = 13f, FADE_TICKS = 20f;
    private static final int LONG_WHITE_OUT = 20;
    private static final int LAST_WHITE_TICKS = 13;
    private static final int MAX_WHITE_TICKS = 400;

    private static boolean isArriving;
    private static int ticksWithoutRide;

    static boolean isArriving() {
        return isArriving;
    }

    static void whiteOut(int ticksUntilWhite) {
        int ramp = ticksUntilWhite <= LONG_WHITE_OUT ? Math.max(1, ticksUntilWhite) : LAST_WHITE_TICKS;
        whiteOutRate = 1f / ramp;
        whiteOutDelay = Math.max(0, ticksUntilWhite - ramp);
        ticksWithoutRide = 0;
        RideClient.play(SoundEvents.BEACON_POWER_SELECT, 0.7f, 1f);
    }

    static void onRideStart() {
        flash = prevFlash = 1f;
        whiteOutRate = 0f;
        whiteOutDelay = 0;
        isArriving = false;
    }

    static void onRideEnd() {
        flash = prevFlash = 1f;
        whiteOutRate = 0f;
        isArriving = true;
        ArrivalView.reset();
    }

    static void clear(Minecraft mc) {
        flash = prevFlash = 0f;
        whiteOutRate = 0f;
        isArriving = false;
        updateHush(mc);
    }

    static void tick(Minecraft mc, boolean isLoading) {
        prevFlash = flash;
        if (flash > 0 && isLoading) {
            flash = prevFlash = 1f;
            if (isArriving) ArrivalView.reset();
        } else if (isArriving && !ArrivalView.isReady(mc)) {
            flash = 1f;
        } else if (whiteOutRate > 0) {
            isArriving = false;
            whiten();
        } else if (!RideClient.isWaitingToStart()) {
            isArriving = false;
            flash = Math.max(0f, flash - 1f / (RideClient.isOpening() ? OPENING_FADE_TICKS : FADE_TICKS));
        }
        updateHush(mc);
    }

    private static void whiten() {
        if (whiteOutDelay > 0) whiteOutDelay--;
        else if (!WarpEntryClose.isPlaying()) flash = Math.min(1f, flash + whiteOutRate);
        flash = Math.max(flash, WarpEntryClose.getWhiteness(1f));
        if (RideClient.isActive()) return;
        ticksWithoutRide++;
        if (ticksWithoutRide > MAX_WHITE_TICKS) whiteOutRate = 0f;
    }

    private static void updateHush(Minecraft mc) {
        RideHush.set(mc, Math.max(RideClient.getFlash(1f), WarpEntryClose.getHush(1f)));
    }
}
