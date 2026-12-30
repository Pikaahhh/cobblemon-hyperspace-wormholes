package dev.hyperspacewormholes.wormholes.client;

import dev.hyperspacewormholes.wormholes.Wormholes;
import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundSource;

public final class UltraWormholeMusic extends LoopingSound {
    private static final float FADE_TICKS = 40f;
    private static final float DUCK_TICKS = 50f;
    private static final float BACK_TICKS = 20f;
    private static final float DUCKED_LEVEL = 0.6f;
    private static final int VANILLA_OFF_TICKS = 40;
    private static final int NO_RIDE_TICKS = 200;
    private static UltraWormholeMusic current;

    private boolean fading;
    private boolean stoppedVanilla;
    private boolean rideSeen;
    private float level = 1f;
    private int ticks;

    private UltraWormholeMusic() {
        super(Wormholes.ULTRA_WORMHOLE_MUSIC, SoundSource.MUSIC);
    }

    public static boolean isPlaying() {
        return current != null && !current.isStopped() && Minecraft.getInstance().getSoundManager().isActive(current);
    }

    public static boolean isPlayingForRide() {
        return isPlaying() && !current.fading;
    }

    public static UltraWormholeMusic getCurrent() {
        return current;
    }

    public static void start() {
        if (isPlayingForRide()) return;
        if (isPlaying()) {
            current.fading = false;
            current.rideSeen = false;
            current.ticks = 0;
            return;
        }
        stopNow();
        current = new UltraWormholeMusic();
        Minecraft.getInstance().getSoundManager().play(current);
        UltraWorldMusic.holdReactiveMusic(current);
    }

    public static void stopVanilla() {
        if (current == null || current.stoppedVanilla) return;
        current.stoppedVanilla = true;
        Minecraft.getInstance().getMusicManager().stopPlaying();
    }

    public static void fadeOut() {
        if (current != null) current.fading = true;
    }

    public static void stopNow() {
        if (current != null) current.stop();
        current = null;
    }

    @Override
    public void tick() {
        ticks++;
        if (RideClient.isActive()) rideSeen = true;
        else if (!rideSeen && ticks > NO_RIDE_TICKS) fading = true;
        if (ticks > VANILLA_OFF_TICKS && !fading) stopVanilla();
        level = getNextLevel();
        volume = SmoothCurve.ease(level);
        if (level > 0) return;
        stop();
        if (current == this) current = null;
    }

    private float getNextLevel() {
        if (!fading) return Math.min(1f, level + 1 / BACK_TICKS);
        if (RideClient.isCovered() && !UltraWorldMusic.isPlayingHere()) {
            return Math.max(Math.min(level, DUCKED_LEVEL), level - 1 / DUCK_TICKS);
        }
        return level - 1 / FADE_TICKS;
    }
}
