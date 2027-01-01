package dev.hyperspacewormholes.wormholes.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.hyperspacewormholes.wormholes.client.BattleExtrasLayout;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.*;

@Pseudo
@Mixin(targets = "name.modid.client.TurnCounterRenderer", remap = false)
public class ExtrasTurnCounterMixin {
    @WrapMethod(method = "render", require = 0)
    private static void hyperspace_wormholes$besideBossBar(GuiGraphics graphics, Operation<Void> original) {
        BattleExtrasLayout.drawTurnCounter(graphics, original);
    }
}
