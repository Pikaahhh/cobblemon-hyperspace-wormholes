package dev.hyperspacewormholes.wormholes.mixin;

import dev.hyperspacewormholes.wormholes.ride.UltraNoBuilding;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(BucketItem.class)
public class UltraNoBucketsMixin {
    @Inject(method = "use", at = @At("HEAD"), cancellable = true)
    private void hyperspace_wormholes$noUltraBuckets(Level level, Player player, InteractionHand hand,
                                                     CallbackInfoReturnable<InteractionResultHolder<ItemStack>> cir) {
        if (!UltraNoBuilding.blocksBuilding(player, level)) return;
        cir.setReturnValue(InteractionResultHolder.fail(player.getItemInHand(hand)));
    }
}
