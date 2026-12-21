package dev.hyperspacewormholes.hyperspace.mixin;

import com.cobblemon.mod.common.api.tms.TMMoveManager;
import com.cobblemon.mod.common.pokemon.Pokemon;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.hyperspacewormholes.hyperspace.LevelScaling;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Uses a boosted Pokemon's real level, so TM compatibility doesn't show pre-evolution moves early. */
@Mixin(value = TMMoveManager.class, remap = false)
public abstract class TMMoveManagerMixin {
    @WrapOperation(method = "getLearnableTMsFromPokemon", at = @At(value = "INVOKE", target = "Lcom/cobblemon/mod/common/pokemon/Pokemon;getLevel()I"))
    private int hyperspace_wormholes$baseLevel(Pokemon pokemon, Operation<Integer> original) {
        return LevelScaling.baseLevel(pokemon);
    }
}
