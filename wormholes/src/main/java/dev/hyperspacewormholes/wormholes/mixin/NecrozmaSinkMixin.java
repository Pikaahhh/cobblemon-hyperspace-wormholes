package dev.hyperspacewormholes.wormholes.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.hyperspacewormholes.wormholes.client.cinematic.NecrozmaSceneCinematic;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Lowers only the drawn model into the floor, so nothing that places the entity can undo it. */
@Mixin(LivingEntityRenderer.class)
public abstract class NecrozmaSinkMixin {
    @Inject(method = "setupRotations(Lnet/minecraft/world/entity/LivingEntity;Lcom/mojang/blaze3d/vertex/PoseStack;FFFF)V",
            at = @At("HEAD"))
    private void hyperspace_wormholes$sink(LivingEntity entity, PoseStack poseStack, float bob, float bodyRot,
                                          float partialTick, float scale, CallbackInfo ci) {
        double offset = NecrozmaSceneCinematic.sink(entity, partialTick);
        if (offset != 0) poseStack.translate(0, offset, 0);
    }
}
