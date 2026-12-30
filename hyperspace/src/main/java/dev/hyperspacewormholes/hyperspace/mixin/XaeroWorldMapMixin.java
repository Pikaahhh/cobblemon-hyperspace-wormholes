package dev.hyperspacewormholes.hyperspace.mixin;

import dev.hyperspacewormholes.hyperspace.MapIcons;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "xaero.map.gui.GuiMap", remap = false)
public abstract class XaeroWorldMapMixin {
    @Shadow private double cameraX;
    @Shadow private double cameraZ;
    @Shadow private double scale;
    @Shadow private double screenScale;
    @Shadow private ResourceKey<Level> lastViewedDimensionId;

    @Inject(method = {"method_25394", "render"}, at = @At("TAIL"), require = 0)
    private void hyperspace_wormholes$icons(GuiGraphics graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        MapIcons.logHook("Xaero's World Map render");
        MapIcons.drawWorldMap(graphics, mouseX, mouseY, cameraX, cameraZ, scale, screenScale, lastViewedDimensionId);
    }
}
