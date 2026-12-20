package dev.hyperspacewormholes.wormholes.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.hyperspacewormholes.wormholes.ride.UltraDimensions;
import net.minecraft.world.level.chunk.status.ChunkStatusTasks;
import net.minecraft.world.level.chunk.status.WorldGenContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Builds the zones even with Generate Structures off, as their worlds are empty without them. */
@Mixin(ChunkStatusTasks.class)
public abstract class UltraZonesStartedMixin {
    @ModifyExpressionValue(method = "generateStructureStarts", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/WorldOptions;generateStructures()Z"))
    private static boolean hyperspace_wormholes$startZones(boolean generateStructures, @Local(argsOnly = true) WorldGenContext context) {
        return generateStructures || UltraDimensions.isUltra(context.level());
    }
}
