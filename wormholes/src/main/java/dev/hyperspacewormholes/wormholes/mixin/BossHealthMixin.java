package dev.hyperspacewormholes.wormholes.mixin;

import com.cobblemon.mod.common.pokemon.Pokemon;
import dev.hyperspacewormholes.wormholes.ride.NecrozmaFight;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(Pokemon.class)
public abstract class BossHealthMixin {
    @ModifyVariable(method = "setCurrentHealth", at = @At("HEAD"), argsOnly = true, remap = false)
    private int hyperspace_wormholes$holdUp(int health) {
        if (health < 1 && NecrozmaFight.cannotFaint((Pokemon) (Object) this)) return 1;
        return health;
    }
}
