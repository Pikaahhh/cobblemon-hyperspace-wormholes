package dev.hyperspacewormholes.wormholes.mixin;

import dev.hyperspacewormholes.wormholes.client.BossTransition;
import dev.hyperspacewormholes.wormholes.client.cinematic.Cinematics;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Replaces the HUD with the cutscene's fades and flashes. */
@Mixin(Gui.class)
public abstract class CinematicHudMixin {
    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void hyperspace_wormholes$cinematicScreen(GuiGraphics graphics, DeltaTracker delta, CallbackInfo ci) {
        if (Cinematics.hud(graphics, delta) || BossTransition.hidesUi()) ci.cancel();
    }
}
