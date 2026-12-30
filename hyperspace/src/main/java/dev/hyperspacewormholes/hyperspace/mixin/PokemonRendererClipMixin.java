package dev.hyperspacewormholes.hyperspace.mixin;

import net.minecraft.client.renderer.MultiBufferSource;
import com.cobblemon.mod.common.client.render.pokemon.PokemonRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import org.spongepowered.asm.mixin.Mixin;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import dev.hyperspacewormholes.hyperspace.HoopaClip;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;

@Mixin(value = PokemonRenderer.class, remap = false)
public abstract class PokemonRendererClipMixin {
    @WrapMethod(method = "render")
    private void hyperspace_wormholes$clip(PokemonEntity entity, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers,
                                           int light, Operation<Void> original) {
        MultiBufferSource clipped = HoopaClip.wrap(entity, buffers);
        try {
            original.call(entity, yaw, partialTick, pose, clipped, light);
        } finally {
            HoopaClip.finish(clipped);
        }
    }
}
