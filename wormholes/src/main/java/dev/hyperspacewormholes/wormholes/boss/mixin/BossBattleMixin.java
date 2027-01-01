package dev.hyperspacewormholes.wormholes.boss.mixin;

import com.cobblemon.mod.common.api.battles.model.PokemonBattle;
import com.cobblemon.mod.common.api.battles.model.actor.BattleActor;
import com.cobblemon.mod.common.api.net.NetworkPacket;
import com.cobblemon.mod.common.net.messages.client.battle.BattleMakeChoicePacket;
import dev.hyperspacewormholes.wormholes.boss.Bosses;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = PokemonBattle.class, remap = false)
public abstract class BossBattleMixin {
    @Inject(method = "sendSidedUpdate", at = @At("HEAD"))
    private void hyperspace_wormholes$bossHealthShown(BattleActor source, NetworkPacket<?> ally, NetworkPacket<?> opponent,
                                                      boolean spectatorsAsAlly, CallbackInfo ci) {
        Bosses.onHealthChange((PokemonBattle) (Object) this, source, ally, opponent);
    }

    // Cobblemon opens everyone's menu here as well as in BattleActor.turn
    @Inject(method = "sendToActors", at = @At("HEAD"), cancellable = true)
    private void hyperspace_wormholes$holdMenus(NetworkPacket<?> packet, CallbackInfo ci) {
        if (packet instanceof BattleMakeChoicePacket && Bosses.isHoldingMenus((PokemonBattle) (Object) this)) ci.cancel();
    }

    @Inject(method = "broadcastChatMessage", at = @At("TAIL"))
    private void hyperspace_wormholes$shareLine(Component component, CallbackInfo ci) {
        Bosses.shareLine((PokemonBattle) (Object) this, component);
    }
}
