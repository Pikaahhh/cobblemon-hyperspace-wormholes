package dev.hyperspacewormholes.hyperspace.mixin;

import com.cobblemon.mod.common.api.tms.TMMoveManager;
import com.cobblemon.mod.common.pokemon.Pokemon;
import com.llamalad7.mixinextras.injector.wrapoperation.*;
import dev.hyperspacewormholes.hyperspace.LevelScaling;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

// TM compatibility shows pre-evolution moves early without this
@Mixin(value = TMMoveManager.class, remap = false)
public abstract class TMMoveManagerMixin {
    @WrapOperation(method = "getLearnableTMsFromPokemon",
            at = @At(value = "INVOKE", target = "Lcom/cobblemon/mod/common/pokemon/Pokemon;getLevel()I"))
    private int hyperspace_wormholes$baseLevel(Pokemon pokemon, Operation<Integer> original) {
        return LevelScaling.getRealLevel(pokemon);
    }
}
