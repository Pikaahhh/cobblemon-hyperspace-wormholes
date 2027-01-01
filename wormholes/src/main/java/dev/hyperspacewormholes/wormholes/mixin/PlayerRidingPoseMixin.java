package dev.hyperspacewormholes.wormholes.mixin;

import com.cobblemon.mod.common.client.render.player.MountedPlayerRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.hyperspacewormholes.wormholes.client.*;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntityRenderer.class)
public abstract class PlayerRidingPoseMixin {
    private static final String RENDER = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;"
            + "Lnet/minecraft/client/renderer/MultiBufferSource;I)V";

    @Unique private RiderBody hyperspace_wormholes$body;
    @Unique private PoseStack.Pose hyperspace_wormholes$pose;

    @Inject(method = RENDER, at = @At("HEAD"))
    private void hyperspace_wormholes$findBody(LivingEntity entity, float yaw, float partialTick, PoseStack poseStack,
                                               MultiBufferSource buffers, int light, CallbackInfo ci) {
        hyperspace_wormholes$body = RiderPoses.getBody(entity, partialTick);
        if (hyperspace_wormholes$body == null) return;
        hyperspace_wormholes$pose = RiderPoses.getModelPose(entity, hyperspace_wormholes$body, poseStack, partialTick);
    }

    @Inject(method = RENDER, at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lnet/minecraft/client/model/EntityModel;setupAnim(Lnet/minecraft/world/entity/Entity;FFFFF)V"))
    private void hyperspace_wormholes$holdOn(LivingEntity entity, float yaw, float partialTick, PoseStack poseStack,
                                             MultiBufferSource buffers, int light, CallbackInfo ci) {
        if (hyperspace_wormholes$body == null) return;
        if (!(((LivingEntityRenderer<?, ?>) (Object) this).getModel() instanceof PlayerModel<?> model)) return;
        // Cobblemon moves the whole player again right before drawing it
        MountedPlayerRenderer.shouldApplyRootAnimation = false;
        poseStack.last().pose().set(hyperspace_wormholes$pose.pose());
        poseStack.last().normal().set(hyperspace_wormholes$pose.normal());
        hyperspace_wormholes$body.apply(model);
    }
}
