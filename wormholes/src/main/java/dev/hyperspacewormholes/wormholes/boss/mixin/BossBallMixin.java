package dev.hyperspacewormholes.wormholes.boss.mixin;

import com.cobblemon.mod.common.api.battles.model.PokemonBattle;
import com.cobblemon.mod.common.entity.pokeball.EmptyPokeBallEntity;
import com.cobblemon.mod.common.entity.pokemon.PokemonServerDelegate;
import dev.hyperspacewormholes.wormholes.boss.BossCatching;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;

@Mixin(EmptyPokeBallEntity.class)
public abstract class BossBallMixin {
    @Redirect(method = "onHitEntity", at = @At(value = "INVOKE",
            target = "Lcom/cobblemon/mod/common/entity/pokemon/PokemonServerDelegate;getBattle()Lcom/cobblemon/mod/common/api/battles/model/PokemonBattle;",
            remap = false))
    private PokemonBattle hyperspace_wormholes$throwersBattle(PokemonServerDelegate delegate) {
        return BossCatching.getBallBattle(delegate.getEntity(), (EmptyPokeBallEntity) (Object) this, delegate.getBattle());
    }
}
