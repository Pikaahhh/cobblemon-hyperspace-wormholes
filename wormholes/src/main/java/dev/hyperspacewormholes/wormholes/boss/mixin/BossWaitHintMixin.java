package dev.hyperspacewormholes.wormholes.boss.mixin;

import com.cobblemon.mod.common.battles.MoveActionResponse;
import com.cobblemon.mod.common.client.gui.battle.BattleGUI;
import com.cobblemon.mod.common.client.gui.battle.subscreen.*;
import com.cobblemon.mod.common.client.render.RenderHelperKt;
import dev.hyperspacewormholes.wormholes.client.BossClient;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.MutableComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BattleGUI.class)
public abstract class BossWaitHintMixin {
    @Inject(method = "render", at = @At("TAIL"))
    private void hyperspace_wormholes$waitHint(GuiGraphics context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        MutableComponent hint = BossClient.getWaitHint();
        BattleGUI gui = (BattleGUI) (Object) this;
        float opacity = 0.75F * gui.getOpacity();
        if (hint == null || gui.getCurrentActionSelection() != null || opacity < 0.05F) return;
        int colour = 0x00FFFFFF + ((int) (opacity * 255) << 24);
        RenderHelperKt.drawScaledText(context, null, hint, context.guiWidth() / 2, context.guiHeight() / 5 + 11, 1F, opacity,
                Integer.MAX_VALUE, colour, true, false, null, null);
    }

    @Inject(method = "changeActionSelection", at = @At("HEAD"), cancellable = true, remap = false)
    private void hyperspace_wormholes$skipPicker(BattleActionSelection selection, CallbackInfo ci) {
        if (!(selection instanceof BattleTargetSelection picker) || !BossClient.hasNothingToPick(picker)) return;
        ci.cancel();
        ((BattleGUI) (Object) this).selectAction(picker.getRequest(),
                new MoveActionResponse(picker.getMove().getId(), BossClient.getOnlyTarget(picker), picker.getGimmickID()));
    }
}
