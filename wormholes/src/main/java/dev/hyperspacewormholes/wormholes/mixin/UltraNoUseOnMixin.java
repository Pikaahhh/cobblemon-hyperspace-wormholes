package dev.hyperspacewormholes.wormholes.mixin;

import dev.hyperspacewormholes.wormholes.ride.UltraNoBuilding;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(ItemStack.class)
public class UltraNoUseOnMixin {
    @Inject(method = "useOn", at = @At("HEAD"), cancellable = true)
    private void hyperspace_wormholes$noUltraUseOn(UseOnContext context, CallbackInfoReturnable<InteractionResult> cir) {
        if (UltraNoBuilding.blocksInUltraSpace(context.getPlayer(), context.getLevel())) {
            cir.setReturnValue(InteractionResult.PASS);
        }
    }
}
