package dev.hyperspacewormholes.wormholes.mixin;

import com.cobblemon.mod.common.client.battle.ActiveClientBattlePokemon;
import com.cobblemon.mod.common.client.gui.battle.BattleOverlay;
import com.llamalad7.mixinextras.sugar.Local;
import dev.hyperspacewormholes.wormholes.client.BossHud;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value = BattleOverlay.class, remap = false)
public abstract class BossTileMixin {
    @Inject(method = "drawTile", at = @At("HEAD"), cancellable = true)
    private void hyperspace_wormholes$hideBossTile(CallbackInfo ci, @Local(argsOnly = true) float tickDelta,
                                                    @Local(argsOnly = true) ActiveClientBattlePokemon pokemon,
                                                    @Local(argsOnly = true, ordinal = 0) boolean left) {
        if (left || !BossHud.hidesOpponentTiles()) return;
        pokemon.animate(tickDelta); // Drawing the tile usually does this
        ci.cancel();
    }
}
