package dev.hyperspacewormholes.wormholes.mixin;

import dev.hyperspacewormholes.wormholes.client.cinematic.Cinematics;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(MouseHandler.class)
public abstract class CinematicMouseMixin {
    @Inject(method = "turnPlayer", at = @At("HEAD"), cancellable = true)
    private void hyperspace_wormholes$noTurning(CallbackInfo ci) {
        if (Cinematics.isPlaying()) ci.cancel();
    }
}
