package dev.hyperspacewormholes.wormholes.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import dev.hyperspacewormholes.wormholes.ride.OwnEncounters;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(ServerLevel.class)
public abstract class OwnServerLevelMixin {
    @Inject(method = "tickNonPassenger", at = @At("HEAD"))
    private void hyperspace_wormholes$tickStarts(Entity entity, CallbackInfo ci) {
        OwnEncounters.onTickStart(entity);
    }

    @Inject(method = "tickNonPassenger", at = @At("RETURN"))
    private void hyperspace_wormholes$tickEnds(CallbackInfo ci) {
        OwnEncounters.onTickEnd();
    }

    @Inject(method = "addFreshEntity", at = @At("HEAD"))
    private void hyperspace_wormholes$appears(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        OwnEncounters.claimDrop(entity);
    }

    @Inject(method = "sendParticles(Lnet/minecraft/server/level/ServerPlayer;ZDDDLnet/minecraft/network/protocol/Packet;)Z",
            at = @At("HEAD"), cancellable = true)
    private void hyperspace_wormholes$seen(CallbackInfoReturnable<Boolean> cir, @Local(argsOnly = true) ServerPlayer player) {
        if (!OwnEncounters.canHear(player)) cir.setReturnValue(false);
    }
}
