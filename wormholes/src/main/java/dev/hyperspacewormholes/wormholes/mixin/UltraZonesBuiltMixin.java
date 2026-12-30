package dev.hyperspacewormholes.wormholes.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.hyperspacewormholes.wormholes.ride.UltraDimensions;
import net.minecraft.world.level.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(StructureManager.class)
public abstract class UltraZonesBuiltMixin {
    @Shadow @Final private LevelAccessor level;

    @ModifyReturnValue(method = "shouldGenerateStructures", at = @At("RETURN"))
    private boolean hyperspace_wormholes$buildZones(boolean generateStructures) {
        return generateStructures || level instanceof WorldGenLevel world && UltraDimensions.isOurs(world.getLevel());
    }
}
