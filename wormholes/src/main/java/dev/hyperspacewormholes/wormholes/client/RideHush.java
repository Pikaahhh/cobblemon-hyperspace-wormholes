package dev.hyperspacewormholes.wormholes.client;

import dev.hyperspacewormholes.wormholes.mixin.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;

public final class RideHush {
    // Silent sounds never start and would still be missing after the ride
    private static final float MIN_VOLUME = 0.0005f;
    private static float worldVolume = 1f;
    private static boolean rideMusic;

    static void set(Minecraft mc, float hush) {
        if (UltraWormholeMusic.isPlaying()) rideMusic = true;
        else if (hush <= 0) rideMusic = false;
        float target = Math.max(MIN_VOLUME, 1 - hush);
        if (target == worldVolume) return;
        worldVolume = target;
        var engine = (SoundEngineAccessor) ((SoundManagerAccessor) mc.getSoundManager()).hyperspace_wormholes$getSoundEngine();
        if (!engine.hyperspace_wormholes$isLoaded()) return;
        engine.hyperspace_wormholes$getInstanceToChannel().forEach((sound, handle) -> {
            float volume = engine.hyperspace_wormholes$calculateVolume(sound);
            handle.execute(channel -> channel.setVolume(volume));
        });
    }

    public static float getVolume(SoundInstance sound) {
        boolean belongsToRide = sound instanceof UltraWormholeMusic || rideMusic && sound instanceof UltraWorldMusic;
        return belongsToRide ? 1f : worldVolume;
    }
}
