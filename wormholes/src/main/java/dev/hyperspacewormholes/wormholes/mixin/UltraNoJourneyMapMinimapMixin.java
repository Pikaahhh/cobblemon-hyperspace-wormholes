package dev.hyperspacewormholes.wormholes.mixin;

import dev.hyperspacewormholes.wormholes.ride.UltraZones;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "journeymap.client.ui.minimap.MiniMap", remap = false)
public class UltraNoJourneyMapMinimapMixin {
    @Inject(method = "drawMap*", at = @At("HEAD"), cancellable = true, require = 0)
    private void hyperspace_wormholes$notInUltraSpace(CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && UltraZones.isUltraSpace(mc.level)) ci.cancel();
    }
}
