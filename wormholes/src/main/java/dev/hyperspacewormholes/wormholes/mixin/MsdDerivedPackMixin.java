package dev.hyperspacewormholes.wormholes.mixin;

import dev.hyperspacewormholes.wormholes.msd.MsdDerivedPack;
import java.util.List;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Adds MsdDerivedPack to the resource packs the game loads. */
@Mixin(MultiPackResourceManager.class)
public abstract class MsdDerivedPackMixin {
    @ModifyVariable(method = "<init>", at = @At("HEAD"), argsOnly = true)
    private static List<PackResources> hyperspace_wormholes$addDerivedPack(List<PackResources> packs) {
        return MsdDerivedPack.above(packs);
    }
}
