package dev.hyperspacewormholes.wormholes.mixin;

import dev.hyperspacewormholes.wormholes.client.ShaderPacks;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "net.irisshaders.iris.uniforms.CommonUniforms", remap = false)
public abstract class PackAmbientMixin {
    @Inject(method = "getNightVision", at = @At("RETURN"), cancellable = true, require = 0, remap = false)
    private static void hyperspace_wormholes$ambient(CallbackInfoReturnable<Float> cir) {
        float ambient = ShaderPacks.getAmbientLight();
        if (ambient > cir.getReturnValue()) cir.setReturnValue(ambient);
    }
}
