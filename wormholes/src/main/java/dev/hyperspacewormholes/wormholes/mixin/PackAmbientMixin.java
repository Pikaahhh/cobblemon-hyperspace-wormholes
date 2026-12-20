package dev.hyperspacewormholes.wormholes.mixin;

import dev.hyperspacewormholes.wormholes.client.ShaderPacks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Iris's nightVision uniform is how shader packs find out about our dimensions' light (ShaderPacks.ambient). */
@Pseudo
@Mixin(targets = "net.irisshaders.iris.uniforms.CommonUniforms", remap = false)
public abstract class PackAmbientMixin {
    @Inject(method = "getNightVision", at = @At("RETURN"), cancellable = true, require = 0, remap = false)
    private static void hyperspace_wormholes$ambient(CallbackInfoReturnable<Float> cir) {
        float ambient = ShaderPacks.ambient();
        if (ambient > cir.getReturnValue()) cir.setReturnValue(ambient);
    }
}
