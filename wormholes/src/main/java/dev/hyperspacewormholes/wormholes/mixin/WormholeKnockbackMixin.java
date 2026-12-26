package dev.hyperspacewormholes.wormholes.mixin;

import dev.hyperspacewormholes.wormholes.ride.WormholeDestinations;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Pokemon from a wormhole can't be knocked out of reach in Ultra Space. */
@Mixin(LivingEntity.class)
public abstract class WormholeKnockbackMixin {
    @Inject(method = "knockback(DDD)V", at = @At("HEAD"), cancellable = true)
    private void hyperspace_wormholes$noKnockback(double strength, double x, double z, CallbackInfo ci) {
        if (WormholeDestinations.staysPut((LivingEntity) (Object) this)) ci.cancel();
    }
}
