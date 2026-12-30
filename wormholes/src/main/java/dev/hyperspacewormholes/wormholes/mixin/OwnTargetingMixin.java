package dev.hyperspacewormholes.wormholes.mixin;

import dev.hyperspacewormholes.wormholes.ride.OwnEncounters;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(TargetingConditions.class)
public abstract class OwnTargetingMixin {
    @Inject(method = "test", at = @At("HEAD"), cancellable = true)
    private void hyperspace_wormholes$unseen(LivingEntity targeter, LivingEntity target,
                                             CallbackInfoReturnable<Boolean> cir) {
        if (OwnEncounters.cannotInteract(targeter, target)) cir.setReturnValue(false);
    }
}
