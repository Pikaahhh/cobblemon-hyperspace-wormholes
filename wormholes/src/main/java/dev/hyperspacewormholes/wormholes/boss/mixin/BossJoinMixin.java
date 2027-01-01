package dev.hyperspacewormholes.wormholes.boss.mixin;

import com.cobblemon.mod.common.api.storage.party.PartyStore;
import com.cobblemon.mod.common.battles.*;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import dev.hyperspacewormholes.wormholes.boss.*;
import dev.hyperspacewormholes.wormholes.modes.Minibosses;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// Asymmetric Battles starts its own battle here, so ours has to go first
@Mixin(value = BattleBuilder.class, priority = 900)
public abstract class BossJoinMixin {
    @Inject(method = "pve", at = @At("HEAD"), cancellable = true, remap = false)
    private void hyperspace_wormholes$joinBoss(ServerPlayer player, PokemonEntity entity, UUID lead, BattleFormat format, boolean clone,
            boolean heal, float flee, PartyStore party, CallbackInfoReturnable<BattleStartResult> cir) {
        BattleStartResult miniboss = Minibosses.startBattle(player, entity, lead);
        if (miniboss != null) {
            cir.setReturnValue(miniboss);
            return;
        }
        Boss boss = Bosses.get(entity);
        if (boss != null) cir.setReturnValue(boss.joinBySendingOut(player, lead));
    }
}
