package dev.hyperspacewormholes.wormholes.mixin;

import dev.hyperspacewormholes.wormholes.ride.UltraNoBuilding;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Items do nothing to blocks in Ultra Space, except in creative. This passes instead of failing, so a Poke Ball
 * still flies and a boat still goes on water. It comes after the block's own use, so doors and buttons work.
 */
@Mixin(ItemStack.class)
public class UltraNoUseOnMixin {
    @Inject(method = "useOn", at = @At("HEAD"), cancellable = true)
    private void hyperspace_wormholes$noUltraUseOn(UseOnContext context, CallbackInfoReturnable<InteractionResult> cir) {
        if (UltraNoBuilding.blocks(context.getPlayer(), context.getLevel())) cir.setReturnValue(InteractionResult.PASS);
    }
}
