package dev.hyperspacewormholes.hyperspace.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.hyperspacewormholes.hyperspace.*;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityRenderDispatcher.class)
public abstract class EntityRenderDispatcherMixin {
    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void hyperspace_wormholes$colourLater(Entity entity, double x, double y, double z, float yaw, float partialTicks,
                                      PoseStack poseStack, MultiBufferSource buffers, int light, CallbackInfo ci) {
        if (HyperspaceGrey.isHidden(entity) || OtherPlayersLegendaries.isHidden(entity)) ci.cancel();
    }
}
