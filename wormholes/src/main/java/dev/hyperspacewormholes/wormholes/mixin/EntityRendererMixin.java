package dev.hyperspacewormholes.wormholes.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.hyperspacewormholes.wormholes.client.*;
import dev.hyperspacewormholes.wormholes.client.battlecamera.BattleCamera;
import dev.hyperspacewormholes.wormholes.client.cinematic.UltraBurstCinematic;
import dev.hyperspacewormholes.wormholes.ride.*;
import dev.hyperspacewormholes.wormholes.Wormholes;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(EntityRenderer.class)
public abstract class EntityRendererMixin {
    @Inject(method = "getPackedLightCoords", at = @At("RETURN"), cancellable = true)
    private void hyperspace_wormholes$lit(Entity entity, float partialTick, CallbackInfoReturnable<Integer> cir) {
        if (entity.level().dimension() != Wormholes.ULTRA_WARP || !ShaderPacks.isInUse()) return;
        cir.setReturnValue(LightTexture.FULL_BRIGHT);
    }

    @ModifyExpressionValue(method = "shouldRender", at = @At(value = "FIELD",
            target = "Lnet/minecraft/world/entity/Entity;noCulling:Z"))
    private boolean hyperspace_wormholes$neverCull(boolean noCulling, @Local(argsOnly = true) Entity entity) {
        if (noCulling || RiderArrivalClient.isEmerging(entity) || UltraBurstCinematic.isBoss(entity)) return true;
        if (WildsShadows.isShadow(entity) && UltraZones.isZone(entity.level())) return true;
        if (entity instanceof RemotePlayer && UltraDimensions.isUltra(entity.level())) return true;
        return StaticPokemon.isStatic(entity);
    }

    @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true, require = 0)
    private void hyperspace_wormholes$battlerNotCulled(Entity entity, Frustum frustum, double camX, double camY, double camZ,
                                                       CallbackInfoReturnable<Boolean> cir) {
        if (BattleCamera.isBattler(entity) && entity.shouldRender(camX, camY, camZ)) cir.setReturnValue(true);
    }
}
