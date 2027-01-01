package dev.hyperspacewormholes.wormholes.mixin;

import dev.hyperspacewormholes.wormholes.ride.UltraWarpRide;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.RelativeMovement;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Set;

// You never get off the mount in a ride, so /home would drop you wherever it was
@Mixin(ServerPlayer.class)
public abstract class ServerPlayerTeleportMixin {
    @Inject(method = "teleportTo(Lnet/minecraft/server/level/ServerLevel;DDDLjava/util/Set;FF)Z", at = @At("HEAD"))
    private void hyperspace_wormholes$hopOff(ServerLevel level, double x, double y, double z, Set<RelativeMovement> relative,
                                             float yaw, float pitch, CallbackInfoReturnable<Boolean> cir) {
        UltraWarpRide.hopOffToTeleport((ServerPlayer) (Object) this);
    }

    @Inject(method = "teleportTo(Lnet/minecraft/server/level/ServerLevel;DDDFF)V", at = @At("HEAD"))
    private void hyperspace_wormholes$hopOff(ServerLevel level, double x, double y, double z, float yaw, float pitch,
                                             CallbackInfo ci) {
        UltraWarpRide.hopOffToTeleport((ServerPlayer) (Object) this);
    }
}
