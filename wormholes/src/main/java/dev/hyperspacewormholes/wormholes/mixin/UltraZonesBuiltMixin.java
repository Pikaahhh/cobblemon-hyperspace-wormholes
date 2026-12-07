package dev.hyperspacewormholes.wormholes.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.hyperspacewormholes.wormholes.ride.UltraDimensions;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** Builds the zones' structures in the Ultra worlds even with Generate Structures off (see UltraZonesStartedMixin). */
@Mixin(StructureManager.class)
public abstract class UltraZonesBuiltMixin {
    @Shadow
    @Final
    private LevelAccessor level;

    @ModifyReturnValue(method = "shouldGenerateStructures", at = @At("RETURN"))
    private boolean hyperspace_wormholes$buildZones(boolean generateStructures) {
        return generateStructures || level instanceof WorldGenLevel world && UltraDimensions.isUltra(world.getLevel());
    }
}
