package dev.hyperspacewormholes.wormholes.mixin;

import dev.hyperspacewormholes.wormholes.Wormholes;
import dev.hyperspacewormholes.wormholes.client.ShaderPacks;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Draws entities at full brightness in the wormhole tunnel when shaders are on. */
@Mixin(EntityRenderer.class)
public abstract class WarpRideLightMixin<T extends Entity> {
    @Inject(method = "getPackedLightCoords", at = @At("RETURN"), cancellable = true)
    private void hyperspace_wormholes$lit(T entity, float partialTick, CallbackInfoReturnable<Integer> cir) {
        if (entity.level().dimension() == Wormholes.ULTRA_WARP && ShaderPacks.inUse()) cir.setReturnValue(LightTexture.FULL_BRIGHT);
    }
}
