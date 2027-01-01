package dev.hyperspacewormholes.hyperspace.mixin;

import dev.hyperspacewormholes.hyperspace.HyperspaceGrey;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
public abstract class FabulousLayersMixin {
    // Its layers are already on the screen when we draw in colour, so anything put on them is lost
    @Inject(method = "useShaderTransparency", at = @At("HEAD"), cancellable = true)
    private static void hyperspace_wormholes$drawOnScreen(CallbackInfoReturnable<Boolean> cir) {
        if (HyperspaceGrey.isDrawingColour()) cir.setReturnValue(false);
    }
}
