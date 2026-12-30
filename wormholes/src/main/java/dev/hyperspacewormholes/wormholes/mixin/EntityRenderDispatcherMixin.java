package dev.hyperspacewormholes.wormholes.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.*;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.hyperspacewormholes.wormholes.client.*;
import dev.hyperspacewormholes.wormholes.client.battlecamera.BattleCamera;
import dev.hyperspacewormholes.wormholes.client.cinematic.Cinematics;
import dev.hyperspacewormholes.wormholes.client.render.*;
import dev.hyperspacewormholes.wormholes.ride.WildsShadows;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(EntityRenderDispatcher.class)
public abstract class EntityRenderDispatcherMixin {
    @Unique private boolean hyperspace_wormholes$pushed;

    @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
    private void hyperspace_wormholes$hideOrKeep(CallbackInfoReturnable<Boolean> cir, @Local(argsOnly = true) Entity entity) {
        if (RiderArrivalClient.isEmerging(entity)) cir.setReturnValue(true);
        else if (Cinematics.hides(entity) || BattleCamera.isHidden(entity)) cir.setReturnValue(false);
    }

    @Inject(method = "render", at = @At("HEAD"))
    private void hyperspace_wormholes$emerge(Entity entity, double x, double y, double z, float yaw, float partialTick,
                                             PoseStack poseStack, MultiBufferSource buffers, int light, CallbackInfo ci) {
        hyperspace_wormholes$pushed = RiderArrivalClient.applyTransform(entity, x, y, z, partialTick, poseStack);
    }

    @Inject(method = "render", at = @At("RETURN"))
    private void hyperspace_wormholes$emergeDone(CallbackInfo ci, @Local(argsOnly = true) PoseStack poseStack) {
        if (hyperspace_wormholes$pushed) poseStack.popPose();
        hyperspace_wormholes$pushed = false;
    }

    @ModifyArg(method = "render",
            at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/entity/EntityRenderer;render(Lnet/minecraft/world/entity/Entity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"), index = 4)
    private MultiBufferSource hyperspace_wormholes$silhouette(Entity entity, float yaw, float partialTick, PoseStack poseStack,
                                                              MultiBufferSource buffers, int light) {
        if (WildsShadows.isShadow(entity)) return new SilhouetteBuffers(buffers);
        return buffers;
    }

    @WrapOperation(method = "render",
            at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/entity/EntityRenderer;render(Lnet/minecraft/world/entity/Entity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"))
    private void hyperspace_wormholes$keptMesh(EntityRenderer<Entity> renderer, Entity entity, float yaw, float partialTick,
                                               PoseStack pose, MultiBufferSource buffers, int light, Operation<Void> original) {
        // The mesh gets kept without its position, StatueMeshes adds that every frame
        boolean isDrawn = StatueMeshes.draw(entity, pose, light,
                source -> original.call(renderer, entity, yaw, partialTick, new PoseStack(), source, light));
        if (!isDrawn) original.call(renderer, entity, yaw, partialTick, pose, buffers, light);
    }
}
