package dev.hyperspacewormholes.wormholes.boss.mixin;

import com.cobblemon.mod.common.api.battles.model.PokemonBattle;
import com.cobblemon.mod.common.api.battles.model.actor.BattleActor;
import com.cobblemon.mod.common.api.net.NetworkPacket;
import dev.hyperspacewormholes.wormholes.boss.Bosses;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Makes a boss's HP bar drop when the hit lands, not when Showdown works it out. */
@Mixin(value = PokemonBattle.class, remap = false)
public abstract class BossHealthTimingMixin {
    @Inject(method = "sendSidedUpdate", at = @At("HEAD"))
    private void hyperspace_wormholes$bossHealthShown(BattleActor source, NetworkPacket<?> allySidePacket, NetworkPacket<?> opponentSidePacket,
                                                      boolean spectatorsAsAlly, CallbackInfo ci) {
        Bosses.healthChange((PokemonBattle) (Object) this, source, allySidePacket, opponentSidePacket);
    }
}
