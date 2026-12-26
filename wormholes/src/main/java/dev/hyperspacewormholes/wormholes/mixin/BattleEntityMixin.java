package dev.hyperspacewormholes.wormholes.mixin;

import dev.hyperspacewormholes.wormholes.client.battlecamera.BattleCamera;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Hides the entities the battle camera wants out of its shot. */
@Mixin(EntityRenderDispatcher.class)
public abstract class BattleEntityMixin {
    @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true, require = 0)
    private void hyperspace_wormholes$battleHidden(Entity entity, Frustum frustum, double camX, double camY, double camZ,
                                                   CallbackInfoReturnable<Boolean> cir) {
        if (BattleCamera.hidden(entity)) cir.setReturnValue(false);
    }
}
