package dev.hyperspacewormholes.wormholes.mixin;

import com.cobblemon.mod.common.pokemon.Pokemon;
import dev.hyperspacewormholes.wormholes.ride.NecrozmaFight;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Keeps the Necrozma boss from dropping below 1 HP. */
@Mixin(Pokemon.class)
public abstract class BossHealthMixin {
    @ModifyVariable(method = "setCurrentHealth", at = @At("HEAD"), argsOnly = true, remap = false)
    private int hyperspace_wormholes$holdUp(int health) {
        return health < 1 && NecrozmaFight.holdsUp((Pokemon) (Object) this) ? 1 : health;
    }
}
