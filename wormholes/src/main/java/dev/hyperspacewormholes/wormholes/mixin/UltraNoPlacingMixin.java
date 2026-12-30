package dev.hyperspacewormholes.wormholes.mixin;

import dev.hyperspacewormholes.wormholes.ride.UltraNoBuilding;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(BlockItem.class)
public class UltraNoPlacingMixin {
    @Inject(method = "place", at = @At("HEAD"), cancellable = true)
    private void hyperspace_wormholes$noUltraPlacing(BlockPlaceContext context,
                                                     CallbackInfoReturnable<InteractionResult> cir) {
        if (UltraNoBuilding.blocksBuilding(context.getPlayer(), context.getLevel())) {
            cir.setReturnValue(InteractionResult.FAIL);
        }
    }
}
