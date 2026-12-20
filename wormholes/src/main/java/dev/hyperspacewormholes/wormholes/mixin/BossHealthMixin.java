package dev.hyperspacewormholes.wormholes.mixin;

import com.cobblemon.mod.common.pokemon.Pokemon;
import dev.hyperspacewormholes.wormholes.ride.NecrozmaFight;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Cobblemon passes a wild Pokemon's battle health on to its entity, and at 0 the entity dies and drops its loot.
 * This keeps the boss on 1 HP.
 */
@Mixin(Pokemon.class)
public abstract class BossHealthMixin {
    @ModifyVariable(method = "setCurrentHealth", at = @At("HEAD"), argsOnly = true, remap = false)
    private int hyperspace_wormholes$holdUp(int health) {
        return health < 1 && NecrozmaFight.holdsUp((Pokemon) (Object) this) ? 1 : health;
    }
}
