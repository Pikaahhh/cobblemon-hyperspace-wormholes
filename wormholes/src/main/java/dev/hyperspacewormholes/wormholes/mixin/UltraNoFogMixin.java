package dev.hyperspacewormholes.wormholes.mixin;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.hyperspacewormholes.wormholes.client.SkyClouds;
import dev.hyperspacewormholes.wormholes.ride.*;
import dev.hyperspacewormholes.wormholes.Wormholes;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FogType;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FogRenderer.class)
public abstract class UltraNoFogMixin {
    @Inject(method = "setupFog", at = @At("RETURN"), require = 0)
    private static void hyperspace_wormholes$noUltraFog(Camera camera, FogRenderer.FogMode mode, float renderDistance,
                                                     boolean foggy, float partialTick, CallbackInfo ci) {
        Level level = camera.getEntity().level();
        if (mode != FogRenderer.FogMode.FOG_TERRAIN || !UltraDimensions.isOurs(level)) return;
        if (camera.getEntity() instanceof LivingEntity living
                && (living.hasEffect(MobEffects.BLINDNESS) || living.hasEffect(MobEffects.DARKNESS))) return;
        FogType fluid = camera.getFluidInCamera();
        boolean isDeepSea = fluid == FogType.WATER && level.dimension() == Wormholes.ULTRA_DEEP_SEA;
        if (!isDeepSea && fluid != FogType.NONE) return;

        if (isDeepSea) hyperspace_wormholes$fog(Float.MAX_VALUE, Float.MAX_VALUE);
        else if (UltraZones.isSky(level)) hyperspace_wormholes$fog(SkyClouds.FOG_START, SkyClouds.FOG_END);
        else if (level.dimension() == Wormholes.ULTRA_PLANT) hyperspace_wormholes$fog(44, Math.max(renderDistance * 1.6f, 88));
        else if (level.dimension() == Wormholes.ULTRA_RUIN) hyperspace_wormholes$fog(4, Math.min(renderDistance, 96));
        else if (level.dimension() == Wormholes.ULTRA_FOREST) hyperspace_wormholes$fog(24, Math.min(renderDistance * 1.5f, 200));
        else if (!UltraZones.isZone(level)) hyperspace_wormholes$fog(Float.MAX_VALUE, Float.MAX_VALUE);
    }

    @Unique
    private static void hyperspace_wormholes$fog(float start, float end) {
        RenderSystem.setShaderFogStart(start);
        RenderSystem.setShaderFogEnd(end);
    }
}
