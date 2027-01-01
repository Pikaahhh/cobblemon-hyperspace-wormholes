package dev.hyperspacewormholes.wormholes.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.*;
import dev.hyperspacewormholes.wormholes.client.BattleExtrasLayout;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "name.modid.client.WeatherTerrainRenderer", remap = false)
public class ExtrasFieldMixin {
    @WrapMethod(method = "render", require = 0)
    private static void hyperspace_wormholes$underTurnCounter(GuiGraphics graphics, Operation<Void> original) {
        BattleExtrasLayout.drawField(graphics, original);
    }

    // The background is the first thing it draws for each line
    @WrapOperation(method = "render", require = 0, at = @At(value = "INVOKE", remap = true,
            target = "Lnet/minecraft/client/gui/GuiGraphics;fill(IIIII)V"))
    private static void hyperspace_wormholes$moveLine(GuiGraphics graphics, int left, int top, int right, int bottom, int colour,
                                                      Operation<Void> original) {
        BattleExtrasLayout.moveFieldLine(graphics, right);
        original.call(graphics, left, top, right, bottom, colour);
    }
}
