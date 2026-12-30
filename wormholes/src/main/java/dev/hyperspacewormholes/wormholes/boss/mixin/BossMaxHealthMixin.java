package dev.hyperspacewormholes.wormholes.boss.mixin;

import com.cobblemon.mod.common.pokemon.Pokemon;
import dev.hyperspacewormholes.wormholes.boss.Bosses;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Pokemon.class)
public abstract class BossMaxHealthMixin {
    @Inject(method = "getMaxHealth", at = @At("HEAD"), cancellable = true, remap = false)
    private void hyperspace_wormholes$poolMax(CallbackInfoReturnable<Integer> cir) {
        Integer max = Bosses.getMaxHealth((Pokemon) (Object) this);
        if (max != null) cir.setReturnValue(max);
    }

    @ModifyVariable(method = "setCurrentHealth", at = @At("HEAD"), argsOnly = true, remap = false)
    private int hyperspace_wormholes$poolFloor(int health) {
        return health < 1 && Bosses.get((Pokemon) (Object) this) != null ? 1 : health;
    }
}
