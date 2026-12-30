package dev.hyperspacewormholes.hyperspace.mixin;

import dev.diorama.api.DimensionId;
import dev.diorama.render.MapViewport;
import dev.hyperspacewormholes.hyperspace.DioramaIcons;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "dev.diorama.render.AddonOverlay", remap = false)
public class DioramaMapMixin {
    @Inject(method = "drawMarkers", at = @At("TAIL"), require = 0)
    private void hyperspace_wormholes$onDrawn(GuiGraphics graphics, MapViewport.View view, DimensionId dimension, boolean fullScreen,
                                              CallbackInfo ci) {
        if (fullScreen && DimensionId.OVERWORLD.equals(dimension)) DioramaIcons.onMapDrawn(view);
    }
}
