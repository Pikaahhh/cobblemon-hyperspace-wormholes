package dev.hyperspacewormholes.wormholes.mixin;

import com.cobblemon.mod.common.net.serverhandling.pokedex.scanner.*;
import com.cobblemon.mod.common.net.serverhandling.pokemon.interact.InteractPokemonHandler;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.hyperspacewormholes.wormholes.ride.OwnEncounters;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value = {InteractPokemonHandler.class, StartScanningHandler.class, FinishScanningHandler.class}, remap = false)
public abstract class OwnHandlersMixin {
    @ModifyExpressionValue(method = "handle*", at = {@At(value = "INVOKE", remap = true,
            target = "Lnet/minecraft/server/level/ServerLevel;getEntity(Ljava/util/UUID;)Lnet/minecraft/world/entity/Entity;"),
            @At(value = "INVOKE", remap = true,
            target = "Lnet/minecraft/world/level/Level;getEntity(I)Lnet/minecraft/world/entity/Entity;")})
    private Entity hyperspace_wormholes$notTheirs(Entity target, @Local(argsOnly = true) ServerPlayer player) {
        if (target != null && OwnEncounters.isHiddenFrom(target, player)) return null;
        return target;
    }
}
