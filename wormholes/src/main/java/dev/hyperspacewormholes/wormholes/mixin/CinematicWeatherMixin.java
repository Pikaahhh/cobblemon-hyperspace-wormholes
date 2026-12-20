package dev.hyperspacewormholes.wormholes.mixin;

import com.cobblemon.mod.common.client.render.SnowstormParticle;
import dev.hyperspacewormholes.wormholes.client.BossTransition;
import dev.hyperspacewormholes.wormholes.client.cinematic.Cinematics;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Mega Showdown's battle weather is made of particles, so a sandstorm would blow through the whole cutscene.
 * Only the drawing stops.
 */
@Mixin(SnowstormParticle.class)
public abstract class CinematicWeatherMixin {
    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void hyperspace_wormholes$noWeatherInCinematic(CallbackInfo ci) {
        if (!Cinematics.isShowing() && !BossTransition.hidesUi()) return;
        ResourceLocation id = ((SnowstormParticle) (Object) this).getStorm().getEffect().getId();
        if (id.getNamespace().equals("mega_showdown") && (id.getPath().startsWith("weather_") || id.getPath().endsWith("sundrop"))) {
            ci.cancel();
        }
    }
}
