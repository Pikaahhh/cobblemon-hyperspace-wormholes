package dev.hyperspacewormholes.usum.mixin;

import com.cobblemon.mod.common.client.render.pokemon.PokemonRenderer;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.hyperspacewormholes.usum.client.ModelMotion;
import net.minecraft.client.renderer.MultiBufferSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = PokemonRenderer.class, remap = false)
public abstract class ModelMotionMixin {
    @Inject(method = "render", at = @At("HEAD"), require = 0)
    private void horizons_movefx$motionStart(PokemonEntity entity, float yaw, float partialTicks, PoseStack pose,
                                             MultiBufferSource buffers, int light, CallbackInfo ci) {
        ModelMotion.push(entity, partialTicks, pose);
    }

    @Inject(method = "render", at = @At("RETURN"), require = 0)
    private void horizons_movefx$motionEnd(PokemonEntity entity, float yaw, float partialTicks, PoseStack pose,
                                           MultiBufferSource buffers, int light, CallbackInfo ci) {
        ModelMotion.pop(pose);
    }
}
