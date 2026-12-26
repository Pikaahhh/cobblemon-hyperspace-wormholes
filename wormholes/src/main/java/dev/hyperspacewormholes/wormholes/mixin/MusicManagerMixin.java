package dev.hyperspacewormholes.wormholes.mixin;

import dev.hyperspacewormholes.hyperspace.HyperspaceMusic;
import dev.hyperspacewormholes.wormholes.client.UltraWorldMusic;
import dev.hyperspacewormholes.wormholes.client.UltraWormholeMusic;
import net.minecraft.client.sounds.MusicManager;
import net.minecraft.sounds.Music;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Keeps vanilla's music quiet while ours plays. */
@Mixin(MusicManager.class)
public abstract class MusicManagerMixin {
    @Inject(method = "startPlaying", at = @At("HEAD"), cancellable = true)
    private void hyperspace_wormholes$holdForWarpMusic(Music music, CallbackInfo ci) {
        if (UltraWormholeMusic.isPlaying() || UltraWorldMusic.isPlaying() || HyperspaceMusic.inside()) ci.cancel();
    }
}
