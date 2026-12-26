package dev.hyperspacewormholes.wormholes.mixin;

import dev.hyperspacewormholes.wormholes.client.battlecamera.BattleCamera;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Keeps battlers visible while the battle camera is on. */
@Mixin(EntityRenderer.class)
public abstract class BattleCullingMixin {
    @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true, require = 0)
    private void hyperspace_wormholes$battlerNotCulled(Entity entity, Frustum frustum, double camX, double camY, double camZ,
                                                       CallbackInfoReturnable<Boolean> cir) {
        if (BattleCamera.battler(entity) && entity.shouldRender(camX, camY, camZ)) cir.setReturnValue(true);
    }
}
