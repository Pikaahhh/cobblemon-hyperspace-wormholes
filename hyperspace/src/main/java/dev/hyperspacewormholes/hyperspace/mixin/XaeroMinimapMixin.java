package dev.hyperspacewormholes.hyperspace.mixin;

import com.mojang.blaze3d.pipeline.RenderTarget;
import dev.hyperspacewormholes.hyperspace.MapIcons;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "xaero.hud.minimap.element.render.MinimapElementRendererHandler", remap = false)
public class XaeroMinimapMixin {
    @Inject(method = {"render(Lnet/minecraft/class_332;Lnet/minecraft/class_243;FLnet/minecraft/class_276;DLnet/minecraft/class_5321;)V",
            "render(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/world/phys/Vec3;FLcom/mojang/blaze3d/pipeline/RenderTarget;DLnet/minecraft/resources/ResourceKey;)V"},
            at = @At("RETURN"), require = 0)
    private void hyperspace_wormholes$icons(GuiGraphics graphics, Vec3 renderPos, float partialTick, RenderTarget framebuffer,
                                            double backgroundCoordinateScale, ResourceKey<Level> mapDimension, CallbackInfo ci) {
        MapIcons.logHook("Xaero's Minimap render");
        MapIcons.drawMinimap(this, graphics, renderPos, mapDimension);
    }
}
