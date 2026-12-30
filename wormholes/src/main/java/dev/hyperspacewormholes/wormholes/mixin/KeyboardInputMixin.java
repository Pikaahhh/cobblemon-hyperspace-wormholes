package dev.hyperspacewormholes.wormholes.mixin;

import dev.hyperspacewormholes.wormholes.client.cinematic.Cinematics;
import dev.hyperspacewormholes.wormholes.client.RideClient;
import dev.hyperspacewormholes.wormholes.ride.UltraWarpRules;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(KeyboardInput.class)
public abstract class KeyboardInputMixin extends Input {
    @Inject(method = "tick", at = @At("TAIL"))
    private void hyperspace_wormholes$holdStill(CallbackInfo ci) {
        if (Cinematics.isPlaying()) {
            up = false;
            down = false;
            left = false;
            right = false;
            jumping = false;
            shiftKeyDown = false;
            forwardImpulse = 0;
            leftImpulse = 0;
        }
        if (RideClient.isActive() || UltraWarpRules.inWarp(Minecraft.getInstance().player)) jumping = false;
    }
}
