package dev.hyperspacewormholes.wormholes.mixin;

import dev.hyperspacewormholes.wormholes.ride.UltraZones;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The minimap's radar would give away the Pokemon waiting as a shadow. Both the typed render and its bridge are
 * hooked.
 */
@Pseudo
@Mixin(targets = "xaero.hud.minimap.module.MinimapRenderer", remap = false)
public class UltraNoXaeroMinimapMixin {
    @Inject(method = "render*", at = @At("HEAD"), cancellable = true, require = 0)
    private void hyperspace_wormholes$notInUltraSpace(CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && UltraZones.isUltraSpace(mc.level)) ci.cancel();
    }
}
