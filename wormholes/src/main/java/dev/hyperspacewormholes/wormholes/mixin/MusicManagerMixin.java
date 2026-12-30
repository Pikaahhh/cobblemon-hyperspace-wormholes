package dev.hyperspacewormholes.wormholes.mixin;

import dev.hyperspacewormholes.hyperspace.HyperspaceMusic;
import dev.hyperspacewormholes.wormholes.client.*;
import net.minecraft.client.sounds.MusicManager;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(MusicManager.class)
public abstract class MusicManagerMixin {
    @Inject(method = "startPlaying", at = @At("HEAD"), cancellable = true)
    private void hyperspace_wormholes$holdForWarpMusic(CallbackInfo ci) {
        if (UltraWormholeMusic.isPlaying() || UltraWorldMusic.isPlaying() || HyperspaceMusic.isInside()) ci.cancel();
    }
}
