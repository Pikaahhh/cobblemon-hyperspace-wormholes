package dev.hyperspacewormholes.hyperspace.mixin;

import dev.hyperspacewormholes.hyperspace.AdvancementLayout;
import net.minecraft.advancements.AdvancementNode;
import net.minecraft.advancements.TreeNodePosition;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Uses our own layout for the mod's advancement tabs. */
@Mixin(TreeNodePosition.class)
public class AdvancementLayoutMixin {
    @Inject(method = "run", at = @At("TAIL"))
    private static void hyperspace_wormholes$ourSpots(AdvancementNode root, CallbackInfo ci) {
        AdvancementLayout.place(root);
    }
}
