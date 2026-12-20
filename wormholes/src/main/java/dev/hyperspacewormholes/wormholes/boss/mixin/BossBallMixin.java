package dev.hyperspacewormholes.wormholes.boss.mixin;

import com.cobblemon.mod.common.api.battles.model.PokemonBattle;
import com.cobblemon.mod.common.entity.pokeball.EmptyPokeBallEntity;
import com.cobblemon.mod.common.entity.pokemon.PokemonServerDelegate;
import dev.hyperspacewormholes.wormholes.boss.Bosses;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Cobblemon gives a ball that hits a boss to the last battle it joined. This uses the thrower's own battle. */
@Mixin(EmptyPokeBallEntity.class)
public abstract class BossBallMixin {
    // onHitEntity is Projectile's method, so only that name goes through the refmap
    @Redirect(method = "onHitEntity", at = @At(value = "INVOKE",
            target = "Lcom/cobblemon/mod/common/entity/pokemon/PokemonServerDelegate;getBattle()Lcom/cobblemon/mod/common/api/battles/model/PokemonBattle;",
            remap = false))
    private PokemonBattle hyperspace_wormholes$throwersBattle(PokemonServerDelegate delegate) {
        return Bosses.ballBattle(delegate.getEntity(), (EmptyPokeBallEntity) (Object) this, delegate.getBattle());
    }
}
