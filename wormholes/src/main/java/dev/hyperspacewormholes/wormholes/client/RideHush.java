package dev.hyperspacewormholes.wormholes.client;

import dev.hyperspacewormholes.wormholes.mixin.SoundEngineAccessor;
import dev.hyperspacewormholes.wormholes.mixin.SoundManagerAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;

/** Turns the world's sounds down as a ride fades to white. */
public final class RideHush {
    private static final float MIN_VOLUME = 0.0005f;
    private static float worldVolume = 1f;
    private static boolean rideMusic;

    private RideHush() {}

    static void set(Minecraft mc, float quiet) {
        if (UltraWormholeMusic.isPlaying()) rideMusic = true;
        else if (quiet <= 0) rideMusic = false;
        float target = Math.max(MIN_VOLUME, 1 - quiet);
        if (target == worldVolume) return;
        worldVolume = target;
        var engine = (SoundEngineAccessor) ((SoundManagerAccessor) mc.getSoundManager()).hyperspace_wormholes$getSoundEngine();
        if (!engine.hyperspace_wormholes$isLoaded()) return;
        engine.hyperspace_wormholes$getInstanceToChannel().forEach((sound, handle) -> {
            float volume = engine.hyperspace_wormholes$calculateVolume(sound);
            handle.execute(channel -> channel.setVolume(volume));
        });
    }

    public static float volumeFor(SoundInstance sound) {
        return sound instanceof UltraWormholeMusic || rideMusic && sound instanceof UltraWorldMusic ? 1f : worldVolume;
    }
}
