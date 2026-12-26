package dev.hyperspacewormholes.wormholes.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.hyperspacewormholes.wormholes.ride.UltraDimensions;
import net.minecraft.world.level.chunk.status.ChunkStatusTasks;
import net.minecraft.world.level.chunk.status.WorldGenContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Starts our zones even when Generate Structures is off. */
@Mixin(ChunkStatusTasks.class)
public abstract class UltraZonesStartedMixin {
    @ModifyExpressionValue(method = "generateStructureStarts", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/WorldOptions;generateStructures()Z"))
    private static boolean hyperspace_wormholes$startZones(boolean generateStructures, @Local(argsOnly = true) WorldGenContext context) {
        return generateStructures || UltraDimensions.isOurs(context.level());
    }
}
