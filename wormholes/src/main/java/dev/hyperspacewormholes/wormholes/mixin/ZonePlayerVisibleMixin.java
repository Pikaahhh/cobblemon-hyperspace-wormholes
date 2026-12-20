package dev.hyperspacewormholes.wormholes.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.hyperspacewormholes.wormholes.ride.StaticPokemon;
import dev.hyperspacewormholes.wormholes.ride.UltraDimensions;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The game's check that a section has been built can lag in these empty worlds, which hides other players as
 * they arrive.
 */
@Mixin(LevelRenderer.class)
public abstract class ZonePlayerVisibleMixin {
    @ModifyExpressionValue(method = "renderLevel", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/LevelRenderer;isSectionCompiled(Lnet/minecraft/core/BlockPos;)Z"))
    private boolean hyperspace_wormholes$zonePlayers(boolean compiled, @Local Entity entity) {
        return compiled || entity instanceof RemotePlayer && UltraDimensions.isUltra(entity.level()) || StaticPokemon.is(entity);
    }
}
