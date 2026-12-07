package dev.hyperspacewormholes.wormholes.mixin;

import dev.hyperspacewormholes.wormholes.client.RideClient;
import dev.hyperspacewormholes.wormholes.ride.UltraWarpRules;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.KeyboardInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Jump does nothing during the Ultra Warp Ride. A double jump would switch the legend to Cobblemon's flying ride and
 * fight the ride's camera, and the ride only steers with the movement keys anyway.
 */
@Mixin(KeyboardInput.class)
public abstract class RideJumpMixin extends Input {
    @Inject(method = "tick", at = @At("TAIL"))
    private void hyperspace_wormholes$noJumpInRide(boolean sneaking, float sneakSpeed, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        if (RideClient.isActive() || mc.player != null && UltraWarpRules.inWarp(mc.player)) jumping = false;
    }
}
