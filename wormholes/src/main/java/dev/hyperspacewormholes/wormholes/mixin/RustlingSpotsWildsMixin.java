package dev.hyperspacewormholes.wormholes.mixin;

import dev.hyperspacewormholes.hyperspace.Hyperspace;
import dev.hyperspacewormholes.wormholes.ride.UltraZones;
import net.minecraft.server.level.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "net.levelscraft7.rustlingspots.spot.SpotSpawner", remap = false)
public class RustlingSpotsWildsMixin {
    @Inject(method = "trySpawnOneNearPlayer", at = @At("HEAD"), cancellable = true)
    private void hyperspace_wormholes$notInWilds(ServerLevel level, ServerPlayer player, CallbackInfo ci) {
        if (UltraZones.isZone(level) || level.dimension() == Hyperspace.HYPERSPACE) ci.cancel();
    }
}
