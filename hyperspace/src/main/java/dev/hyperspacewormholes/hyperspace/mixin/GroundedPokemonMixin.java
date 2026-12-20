package dev.hyperspacewormholes.hyperspace.mixin;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Cobblemon flips any Pokemon to flying when its path hits open air, which turns its gravity off and leaves it
 * sliding through the air. This keeps the ones that can't fly on the ground.
 */
@Mixin(value = PokemonEntity.class, remap = false)
public abstract class GroundedPokemonMixin {
    @Inject(method = "setFlying", at = @At("HEAD"), cancellable = true)
    private void hyperspace_wormholes$onlyFlyersFly(boolean state, CallbackInfo ci) {
        PokemonEntity pokemon = (PokemonEntity) (Object) this;
        if (state && !pokemon.canFly() && !pokemon.isVehicle()) ci.cancel();
    }
}
