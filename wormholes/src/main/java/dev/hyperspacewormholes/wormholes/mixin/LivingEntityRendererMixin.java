package dev.hyperspacewormholes.wormholes.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.hyperspacewormholes.wormholes.client.cinematic.NecrozmaSceneCinematic;
import dev.hyperspacewormholes.wormholes.client.RideBody;
import dev.hyperspacewormholes.wormholes.ride.WildsShadows;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin {
    @Inject(method = "setupRotations", at = @At("HEAD"))
    private void hyperspace_wormholes$bankAndSink(LivingEntity entity, PoseStack poseStack, float bob, float yBodyRot,
                                                  float partialTick, float scale, CallbackInfo ci) {
        RideBody.applyBank(entity, poseStack, partialTick);
        poseStack.translate(0, NecrozmaSceneCinematic.getFloorOffset(entity, partialTick), 0);
    }

    @Inject(method = "setupRotations", at = @At("TAIL"))
    private void hyperspace_wormholes$swoopTilt(LivingEntity entity, PoseStack poseStack, float bob, float yBodyRot,
                                                float partialTick, float scale, CallbackInfo ci) {
        if (!WildsShadows.isFlyingShadow(entity)) return;
        float middle = entity.getBbHeight() / 2 / Math.max(scale, 0.01f);
        poseStack.rotateAround(Axis.XP.rotationDegrees(-Mth.lerp(partialTick, entity.xRotO, entity.getXRot())), 0, middle, 0);
    }
}
