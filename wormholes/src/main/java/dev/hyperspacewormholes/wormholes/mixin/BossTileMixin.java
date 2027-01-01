package dev.hyperspacewormholes.wormholes.mixin;

import com.cobblemon.mod.common.client.battle.ActiveClientBattlePokemon;
import com.cobblemon.mod.common.client.gui.battle.BattleOverlay;
import com.llamalad7.mixinextras.injector.wrapoperation.*;
import com.llamalad7.mixinextras.sugar.Local;
import dev.hyperspacewormholes.wormholes.client.*;
import net.minecraft.client.gui.GuiGraphics;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.Mixin;

// Goes before Battle Extras or it still draws its own tile
@Mixin(value = BattleOverlay.class, remap = false, priority = 900)
public abstract class BossTileMixin {
    @Inject(method = "drawTile", at = @At("HEAD"), cancellable = true)
    private void hyperspace_wormholes$hideBossTile(CallbackInfo ci, @Local(argsOnly = true) float tickDelta,
                                                    @Local(argsOnly = true) ActiveClientBattlePokemon pokemon,
                                                    @Local(argsOnly = true, ordinal = 0) boolean left) {
        if (left || !BossHud.isShowing()) return;
        pokemon.animate(tickDelta); // Drawing the tile usually does this
        ci.cancel();
    }

    // The portrait gets cropped where the tile normally sits, so a smaller one ends up with an empty box
    @WrapOperation(method = "drawBattleTile", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphics;enableScissor(IIII)V", remap = true))
    private void hyperspace_wormholes$cropAllyPortrait(GuiGraphics g, int left, int top, int right, int bottom, Operation<Void> crop) {
        if (!BossAlliesHud.isDrawing()) {
            crop.call(g, left, top, right, bottom);
            return;
        }
        Matrix4f pose = g.pose().last().pose();
        Vector3f start = pose.transformPosition(left, top, 0f, new Vector3f());
        Vector3f end = pose.transformPosition(right, bottom, 0f, new Vector3f());
        crop.call(g, Math.round(start.x), Math.round(start.y), Math.round(end.x), Math.round(end.y));
    }
}
