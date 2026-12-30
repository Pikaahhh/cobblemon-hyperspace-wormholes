package dev.hyperspacewormholes.hyperspace.mixin;

import dev.hyperspacewormholes.hyperspace.HyperspaceGrey;
import java.util.function.Predicate;
import net.minecraft.client.Camera;
import net.minecraft.client.particle.*;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.culling.Frustum;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ParticleEngine.class)
public abstract class ParticleEngineMixin {
    @Inject(method = "render(Lnet/minecraft/client/renderer/LightTexture;Lnet/minecraft/client/Camera;FLnet/minecraft/client/renderer/culling/Frustum;Ljava/util/function/Predicate;)V", at = @At("HEAD"), cancellable = true)
    private void hyperspace_wormholes$colourLater(LightTexture lightTexture, Camera camera, float partialTick, Frustum frustum,
                                                  Predicate<ParticleRenderType> types, CallbackInfo ci) {
        if (HyperspaceGrey.shouldHoldParticles()) ci.cancel();
    }
}
