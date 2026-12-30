package dev.hyperspacewormholes.wormholes.mixin;

import dev.hyperspacewormholes.wormholes.msd.MsdDerivedPack;
import java.util.List;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(MultiPackResourceManager.class)
public abstract class MsdDerivedPackMixin {
    @ModifyVariable(method = "<init>", at = @At("HEAD"), argsOnly = true)
    private static List<PackResources> hyperspace_wormholes$addDerivedPack(List<PackResources> packs) {
        return MsdDerivedPack.addAbove(packs);
    }
}
