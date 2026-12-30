package dev.hyperspacewormholes.wormholes.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.hyperspacewormholes.wormholes.ride.*;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(LevelRenderer.class)
public abstract class ZonePlayerVisibleMixin {
    @ModifyExpressionValue(method = "renderLevel", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/LevelRenderer;isSectionCompiled(Lnet/minecraft/core/BlockPos;)Z"))
    private boolean hyperspace_wormholes$zonePlayers(boolean compiled, @Local Entity entity) {
        // Vanilla hides them until the chunk they're in is ready to draw
        if (compiled || StaticPokemon.isStatic(entity)) return true;
        return entity instanceof RemotePlayer && UltraDimensions.isUltra(entity.level());
    }
}
