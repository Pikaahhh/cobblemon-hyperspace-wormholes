package dev.hyperspacewormholes.wormholes.mixin;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.cobblemon.mod.common.net.serverhandling.ChallengeHandler;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.hyperspacewormholes.wormholes.ride.CraterGiants;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Cobblemon only starts a battle within battleWildMaxDistance, and the giant Celesteela's body is further than
 * that from the end of the walk. CraterGiantReachMixin is the client's half.
 */
@Mixin(value = ChallengeHandler.class, remap = false)
public abstract class CraterGiantChallengeMixin {
    @WrapOperation(method = "handle",
            at = @At(value = "INVOKE", remap = true, target = "Lcom/cobblemon/mod/common/util/PlayerExtensionsKt;canInteractWith(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/world/entity/LivingEntity;F)Z"))
    private boolean hyperspace_wormholes$craterReach(ServerPlayer player, LivingEntity target, float maxDistance,
                                                     Operation<Boolean> original) {
        if (original.call(player, target, maxDistance)) return true;
        return target instanceof PokemonEntity giant && CraterGiants.inReach(player, giant);
    }
}
