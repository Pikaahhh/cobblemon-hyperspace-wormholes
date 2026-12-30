package dev.hyperspacewormholes.wormholes.mixin;

import com.cobblemon.mod.common.client.gui.battle.BattleGUI;
import dev.hyperspacewormholes.wormholes.client.cinematic.Cinematics;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(BattleGUI.class)
public abstract class CinematicBattleUiMixin {
    @Inject(method = {"render", "renderBackground"}, at = @At("HEAD"), cancellable = true, require = 2)
    private void hyperspace_wormholes$hideForCinematic(CallbackInfo ci) {
        if (Cinematics.isShowing()) ci.cancel();
    }
}
