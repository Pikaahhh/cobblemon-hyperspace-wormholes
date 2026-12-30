package dev.hyperspacewormholes.wormholes.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.hyperspacewormholes.wormholes.client.*;
import dev.hyperspacewormholes.wormholes.client.battlecamera.BattleCamera;
import dev.hyperspacewormholes.wormholes.client.cinematic.Cinematics;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(Gui.class)
public abstract class GuiMixin {
    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void hyperspace_wormholes$replaceHud(GuiGraphics graphics, DeltaTracker delta, CallbackInfo ci) {
        if (RiderArrivalClient.isWatching()) {
            RideHud.render(graphics, delta);
            ci.cancel();
        } else if (Cinematics.renderHud(graphics, delta) || BossTransition.hidesUi()) {
            ci.cancel();
        }
    }

    @Inject(method = {"renderHotbarAndDecorations", "renderExperienceLevel", "renderCrosshair"}, at = @At("HEAD"),
            cancellable = true)
    private void hyperspace_wormholes$hideForRide(CallbackInfo ci) {
        if (RideClient.isActive()) ci.cancel();
    }

    @Inject(method = "renderCrosshair", at = @At("HEAD"), cancellable = true, require = 0)
    private void hyperspace_wormholes$noCrosshair(CallbackInfo ci) {
        if (BattleCamera.isActive()) ci.cancel();
    }

    @WrapMethod(method = "renderHotbarAndDecorations")
    private void hyperspace_wormholes$slideBack(GuiGraphics graphics, DeltaTracker delta, Operation<Void> original) {
        float away = RiderArrivalClient.getHudHidden(delta.getGameTimeDeltaPartialTick(false));
        graphics.pose().pushPose();
        graphics.pose().translate(0f, away * 60f, 0f);
        original.call(graphics, delta);
        graphics.pose().popPose();
    }
}
