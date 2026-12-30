package dev.hyperspacewormholes.wormholes.mixin;

import com.cobblemon.mod.common.battles.interpreter.instructions.FaintInstruction;
import com.cobblemon.mod.common.battles.pokemon.BattlePokemon;
import dev.hyperspacewormholes.wormholes.ride.NecrozmaFight;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(FaintInstruction.class)
public abstract class BossFaintMixin {
    @Inject(method = "invoke", at = @At("HEAD"), cancellable = true, remap = false)
    private void hyperspace_wormholes$standing(CallbackInfo ci) {
        BattlePokemon fainting = ((FaintInstruction) (Object) this).getFaintingPokemon();
        if (NecrozmaFight.cannotFaint(fainting.getEffectedPokemon())) ci.cancel();
    }
}
