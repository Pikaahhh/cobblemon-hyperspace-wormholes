package dev.hyperspacewormholes.hyperspace.mixin;

import dev.hyperspacewormholes.hyperspace.OtherPlayersLegendaries;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
    @Inject(method = "isPickable", at = @At("HEAD"), cancellable = true)
    private void hyperspace_wormholes$hiddenBoss(CallbackInfoReturnable<Boolean> cir) {
        if (OtherPlayersLegendaries.isHidden((LivingEntity) (Object) this)) cir.setReturnValue(false);
    }
}
