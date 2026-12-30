package dev.hyperspacewormholes.wormholes.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.hyperspacewormholes.wormholes.client.*;
import dev.hyperspacewormholes.wormholes.client.battlecamera.BattleCamera;
import dev.hyperspacewormholes.wormholes.client.cinematic.Cinematics;
import net.minecraft.client.*;
import net.minecraft.client.gui.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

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

    // NeoForge draws the hotbar piece by piece, not in renderHotbarAndDecorations
    @Inject(method = {"renderHotbar", "maybeRenderJumpMeter", "maybeRenderExperienceBar", "maybeRenderVehicleHealth",
            "maybeRenderSelectedItemName", "maybeRenderSpectatorTooltip", "renderExperienceLevel", "renderCrosshair",
            "renderHealthLevel", "renderArmorLevel", "renderFoodLevel", "renderAirLevel"}, at = @At("HEAD"), cancellable = true)
    private void hyperspace_wormholes$hideForRide(CallbackInfo ci) {
        if (RideClient.isActive()) ci.cancel();
    }

    @Inject(method = "renderCrosshair", at = @At("HEAD"), cancellable = true, require = 0)
    private void hyperspace_wormholes$noCrosshair(CallbackInfo ci) {
        if (BattleCamera.isActive()) ci.cancel();
    }

    @WrapMethod(method = {"renderHotbar", "maybeRenderJumpMeter", "maybeRenderExperienceBar", "maybeRenderVehicleHealth",
            "maybeRenderSelectedItemName", "maybeRenderSpectatorTooltip"})
    private void hyperspace_wormholes$slideBack(GuiGraphics graphics, DeltaTracker delta, Operation<Void> original) {
        hyperspace_wormholes$slide(graphics, () -> original.call(graphics, delta));
    }

    @WrapMethod(method = {"renderHealthLevel", "renderArmorLevel", "renderFoodLevel", "renderAirLevel"})
    private void hyperspace_wormholes$slideStatsBack(GuiGraphics graphics, Operation<Void> original) {
        hyperspace_wormholes$slide(graphics, () -> original.call(graphics));
    }

    @Unique
    private static void hyperspace_wormholes$slide(GuiGraphics graphics, Runnable draw) {
        float partialTick = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
        graphics.pose().pushPose();
        graphics.pose().translate(0f, RiderArrivalClient.getHudHidden(partialTick) * 60f, 0f);
        draw.run();
        graphics.pose().popPose();
    }
}
