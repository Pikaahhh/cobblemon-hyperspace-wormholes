package dev.hyperspacewormholes.wormholes.mixin;

import com.cobblemon.mod.common.client.gui.PartyOverlay;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.hyperspacewormholes.wormholes.client.*;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(PartyOverlay.class)
public abstract class PartyOverlayMixin {
    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void hyperspace_wormholes$hideForRide(CallbackInfo ci) {
        if (RideClient.isActive()) ci.cancel();
    }

    @WrapMethod(method = "render")
    private void hyperspace_wormholes$slideBack(GuiGraphics graphics, DeltaTracker delta, Operation<Void> original) {
        float away = RiderArrivalClient.getHudHidden(delta.getGameTimeDeltaPartialTick(false));
        graphics.pose().pushPose();
        graphics.pose().translate(away * -100f, 0f, 0f);
        original.call(graphics, delta);
        graphics.pose().popPose();
    }
}
