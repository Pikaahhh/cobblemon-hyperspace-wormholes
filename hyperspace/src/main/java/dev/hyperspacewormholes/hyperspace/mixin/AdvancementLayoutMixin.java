package dev.hyperspacewormholes.hyperspace.mixin;

import dev.hyperspacewormholes.hyperspace.HyperspaceAdvancements;
import net.minecraft.advancements.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(TreeNodePosition.class)
public class AdvancementLayoutMixin {
    @Inject(method = "run", at = @At("TAIL"))
    private static void hyperspace_wormholes$ourSpots(AdvancementNode root, CallbackInfo ci) {
        HyperspaceAdvancements.setPositions(root);
    }
}
