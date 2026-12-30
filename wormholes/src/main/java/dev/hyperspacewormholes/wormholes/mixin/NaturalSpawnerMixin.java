package dev.hyperspacewormholes.wormholes.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import dev.hyperspacewormholes.wormholes.ride.UltraWorldSpawns;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.NaturalSpawner;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(NaturalSpawner.class)
public abstract class NaturalSpawnerMixin {
    @Inject(method = "spawnForChunk", at = @At("HEAD"), cancellable = true)
    private static void hyperspace_wormholes$noUltraWorldSpawns(CallbackInfo ci, @Local(argsOnly = true) ServerLevel level) {
        if (UltraWorldSpawns.isBlocked(level)) ci.cancel();
    }
}
