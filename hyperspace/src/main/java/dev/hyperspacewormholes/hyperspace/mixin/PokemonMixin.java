package dev.hyperspacewormholes.hyperspace.mixin;

import com.cobblemon.mod.common.api.moves.MoveTemplate;
import com.cobblemon.mod.common.pokemon.Pokemon;
import dev.hyperspacewormholes.hyperspace.*;
import java.util.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = Pokemon.class, remap = false)
public abstract class PokemonMixin {
    @Inject(method = "getMaxHealth", at = @At("RETURN"), cancellable = true)
    private void hyperspace_wormholes$bossHealth(CallbackInfoReturnable<Integer> cir) {
        Pokemon pokemon = (Pokemon) (Object) this;
        // Health gets worked out while the Pokemon is being created, before it has any saved data
        if (pokemon.getPersistentData() == null) return;
        if (BossSpawns.isBoss(pokemon) || !BossSpawns.getMegaAspect(pokemon).isEmpty()) cir.setReturnValue(cir.getReturnValue() * 2);
    }

    @Inject(method = "getAllAccessibleMoves", at = @At("HEAD"), cancellable = true)
    private void hyperspace_wormholes$baseMoves(CallbackInfoReturnable<Set<MoveTemplate>> cir) {
        Pokemon pokemon = (Pokemon) (Object) this;
        if (!LevelScaling.isBoosted(pokemon)) return;
        Set<MoveTemplate> moves = new HashSet<>(pokemon.getForm().getMoves().getLevelUpMovesUpTo(LevelScaling.getRealLevel(pokemon)));
        pokemon.getBenchedMoves().forEach(benched -> moves.add(benched.getMoveTemplate()));
        moves.addAll(pokemon.getForm().getMoves().getEvolutionMoves());
        cir.setReturnValue(moves);
    }
}
