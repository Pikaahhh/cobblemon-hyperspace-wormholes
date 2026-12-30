package dev.hyperspacewormholes.hyperspace.mixin;

import com.cobblemon.mod.common.pokemon.Pokemon;
import com.cobblemon.mod.common.pokemon.requirements.LevelRequirement;
import dev.hyperspacewormholes.hyperspace.LevelScaling;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// Boosted levels shouldn't bring an evolution early
@Mixin(value = LevelRequirement.class, remap = false)
public abstract class LevelRequirementMixin {
    @Inject(method = "check", at = @At("HEAD"), cancellable = true)
    private void hyperspace_wormholes$baseLevel(Pokemon pokemon, CallbackInfoReturnable<Boolean> cir) {
        LevelRequirement self = (LevelRequirement) (Object) this;
        int level = LevelScaling.getRealLevel(pokemon);
        if (LevelScaling.isBoosted(pokemon)) cir.setReturnValue(level >= self.getMinLevel() && level <= self.getMaxLevel());
    }
}
