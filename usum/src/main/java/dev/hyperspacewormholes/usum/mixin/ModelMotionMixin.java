package dev.hyperspacewormholes.usum.mixin;

import com.cobblemon.mod.common.client.render.pokemon.PokemonRenderer;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.hyperspacewormholes.usum.client.ModelMotion;
import net.minecraft.client.renderer.MultiBufferSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Moves the pose while Cobblemon draws a Pokemon with a model motion. render isn't remapped and is the first
 * method of that name, so the bare name works in dev and in the intermediary jar.
 */
@Mixin(value = PokemonRenderer.class, remap = false)
public abstract class ModelMotionMixin {
    @Inject(method = "render", at = @At("HEAD"), require = 0)
    private void horizons_movefx$motionStart(PokemonEntity entity, float yaw, float partialTicks, PoseStack pose,
                                             MultiBufferSource buffers, int light, CallbackInfo ci) {
        ModelMotion.begin(entity, partialTicks, pose);
    }

    @Inject(method = "render", at = @At("RETURN"), require = 0)
    private void horizons_movefx$motionEnd(PokemonEntity entity, float yaw, float partialTicks, PoseStack pose,
                                           MultiBufferSource buffers, int light, CallbackInfo ci) {
        ModelMotion.end(pose);
    }
}
