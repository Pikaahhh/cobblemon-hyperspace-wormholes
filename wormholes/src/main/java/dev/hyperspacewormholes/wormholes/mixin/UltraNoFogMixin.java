package dev.hyperspacewormholes.wormholes.mixin;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.hyperspacewormholes.wormholes.Wormholes;
import dev.hyperspacewormholes.wormholes.client.SkyClouds;
import dev.hyperspacewormholes.wormholes.ride.UltraDimensions;
import dev.hyperspacewormholes.wormholes.ride.UltraZones;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.material.FogType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Each Ultra world's own fog, or none. Lava, powder snow, Blindness and Darkness still fog. */
@Mixin(FogRenderer.class)
public abstract class UltraNoFogMixin {
    private static final float HAZE_START = 44, HAZE_REACH = 1.6f, RUIN_START = 4, RUIN_END = 96, FOREST_START = 24,
            FOREST_END = 200;

    @Inject(method = "setupFog", at = @At("RETURN"), require = 0)
    private static void hyperspace_wormholes$noUltraFog(Camera camera, FogRenderer.FogMode mode, float renderDistance,
                                                     boolean foggy, float partialTick, CallbackInfo ci) {
        if (mode != FogRenderer.FogMode.FOG_TERRAIN || !UltraDimensions.isUltra(camera.getEntity().level())) return;
        if (camera.getEntity() instanceof LivingEntity living
                && (living.hasEffect(MobEffects.BLINDNESS) || living.hasEffect(MobEffects.DARKNESS))) return;
        if (camera.getFluidInCamera() == FogType.WATER && camera.getEntity().level().dimension() == Wormholes.ULTRA_DEEP_SEA) {
            RenderSystem.setShaderFogStart(Float.MAX_VALUE);
            RenderSystem.setShaderFogEnd(Float.MAX_VALUE);
            return;
        }
        if (camera.getFluidInCamera() != FogType.NONE) return;
        if (UltraZones.isSky(camera.getEntity().level())) {
            RenderSystem.setShaderFogStart(SkyClouds.FOG_START);
            RenderSystem.setShaderFogEnd(SkyClouds.FOG_END);
            return;
        }
        if (camera.getEntity().level().dimension() == Wormholes.ULTRA_PLANT) {
            RenderSystem.setShaderFogStart(HAZE_START);
            RenderSystem.setShaderFogEnd(Math.max(renderDistance * HAZE_REACH, HAZE_START * 2));
            return;
        }
        if (camera.getEntity().level().dimension() == Wormholes.ULTRA_RUIN) {
            RenderSystem.setShaderFogStart(RUIN_START);
            RenderSystem.setShaderFogEnd(Math.min(renderDistance, RUIN_END));
            return;
        }
        if (camera.getEntity().level().dimension() == Wormholes.ULTRA_FOREST) {
            RenderSystem.setShaderFogStart(FOREST_START);
            RenderSystem.setShaderFogEnd(Math.min(renderDistance * 1.5f, FOREST_END));
            return;
        }
        if (UltraZones.isZone(camera.getEntity().level())) return;
        RenderSystem.setShaderFogStart(Float.MAX_VALUE);
        RenderSystem.setShaderFogEnd(Float.MAX_VALUE);
    }
}
