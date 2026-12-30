package dev.hyperspacewormholes.wormholes.boss.mixin;

import com.cobblemon.mod.common.battles.*;
import com.cobblemon.mod.common.client.battle.ActiveClientBattlePokemon;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import java.util.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = {ActiveBattlePokemon.class, ActiveClientBattlePokemon.class}, remap = false)
public abstract class WaveReachMixin {
    // Cobblemon thinks the third one is too far away from your second Pokemon
    @ModifyReturnValue(method = "getAdjacent", at = @At("RETURN"))
    private List<Targetable> hyperspace_wormholes$reachWholeWave(List<Targetable> adjacent) {
        Targetable self = (Targetable) this;
        List<Targetable> foes = new ArrayList<>();
        for (Targetable other : self.getAllActivePokemon()) {
            if (!other.isAllied(self)) foes.add(other);
        }
        if (foes.size() <= self.getFormat().getBattleType().getPokemonPerSide()) return adjacent;
        foes.addAll(adjacent.stream().filter(other -> other.isAllied(self)).toList());
        return foes;
    }
}
