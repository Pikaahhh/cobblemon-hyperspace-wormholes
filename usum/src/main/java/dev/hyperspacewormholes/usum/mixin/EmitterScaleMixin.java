package dev.hyperspacewormholes.usum.mixin;

import com.bedrockk.molang.runtime.value.DoubleValue;
import com.cobblemon.mod.common.client.particle.ParticleStorm;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ParticleStorm.class, remap = false)
public abstract class EmitterScaleMixin {
    @Inject(method = "spawn()V", at = @At("HEAD"), require = 0)
    private void horizons_movefx$emitterScale(CallbackInfo ci) {
        ParticleStorm storm = (ParticleStorm) (Object) this;
        Vector3f scale = storm.getEmitterSpaceMatrix().getMatrix().getScale(new Vector3f());
        storm.getRuntime().getEnvironment().setSimpleVariable("emitter_scale", new DoubleValue((double) scale.x));
    }
}
