package dev.hyperspacewormholes.wormholes.mixin;

import dev.hyperspacewormholes.wormholes.ride.UltraWarpRide;
import dev.hyperspacewormholes.wormholes.ride.UltraWarpRules;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Stops servers from kicking players for flying during a ride. */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class RideFloatingMixin implements UltraWarpRules.FloatingCheck {
    @Shadow public ServerPlayer player;
    @Shadow private boolean clientIsFloating;
    @Shadow private int aboveGroundTickCount;
    @Shadow private boolean clientVehicleIsFloating;
    @Shadow private int aboveGroundVehicleTickCount;

    @Inject(method = "tick", at = @At("HEAD"))
    private void hyperspace_wormholes$heldUp(CallbackInfo ci) {
        if (UltraWarpRide.holdsUp(player)) hyperspace_wormholes$notFloating();
    }

    @Override
    public void hyperspace_wormholes$notFloating() {
        clientIsFloating = false;
        aboveGroundTickCount = 0;
        clientVehicleIsFloating = false;
        aboveGroundVehicleTickCount = 0;
    }
}
