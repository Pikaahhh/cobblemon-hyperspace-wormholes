package dev.hyperspacewormholes.wormholes.mixin;

import com.cobblemon.mod.common.api.battles.model.PokemonBattle;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.hyperspacewormholes.wormholes.ride.OwnEncounters;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value = PokemonBattle.class, remap = false)
public abstract class OwnBattleMixin {
    @WrapMethod(method = "tick")
    private void hyperspace_wormholes$onlyTheirs(Operation<Void> original) {
        OwnEncounters.tickBattle((PokemonBattle) (Object) this, original::call);
    }
}
