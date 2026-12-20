package dev.hyperspacewormholes.wormholes.mixin;

import com.cobblemon.mod.common.api.pokedex.PokedexEntryProgress;
import com.cobblemon.mod.common.client.battle.ActiveClientBattlePokemon;
import com.cobblemon.mod.common.client.gui.battle.BattleOverlay;
import dev.hyperspacewormholes.wormholes.client.BossHud;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Hides the opponent's info tile while BossHud shows. */
@Mixin(value = BattleOverlay.class, remap = false)
public abstract class BossTileMixin {
    @Inject(method = "drawTile", at = @At("HEAD"), cancellable = true)
    private void hyperspace_wormholes$hideBossTile(GuiGraphics context, float tickDelta, ActiveClientBattlePokemon pokemon,
                                                   boolean left, int rank, PokedexEntryProgress dexState, boolean hasCommand,
                                                   boolean isHovered, boolean isCompact, CallbackInfo ci) {
        if (!left && BossHud.hidesOpponentTiles()) {
            // the animations also swap a new Pokemon into its slot, so they still have to run
            pokemon.animate(tickDelta);
            ci.cancel();
        }
    }
}
