package dev.hyperspacewormholes.wormholes.boss.mixin;

import com.cobblemon.mod.common.api.battles.model.PokemonBattle;
import com.cobblemon.mod.common.battles.interpreter.instructions.FaintInstruction;
import com.cobblemon.mod.common.battles.pokemon.BattlePokemon;
import dev.hyperspacewormholes.wormholes.boss.Bosses;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FaintInstruction.class)
public abstract class BossFaintSkipMixin {
    // Its last HP is for the catch phase. Boss decides when it's over
    @Inject(method = "invoke", at = @At("HEAD"), cancellable = true, remap = false)
    private void hyperspace_wormholes$bossStands(PokemonBattle battle, CallbackInfo ci) {
        BattlePokemon fainting = ((FaintInstruction) (Object) this).getFaintingPokemon();
        if (fainting != null && Bosses.get(fainting.getEffectedPokemon()) != null) ci.cancel();
    }
}
