package dev.hyperspacewormholes.wormholes.boss.mixin;

import com.cobblemon.mod.common.client.battle.ClientBattle;
import com.cobblemon.mod.common.client.gui.battle.BattleGUI;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ClientBattle.class, remap = false)
public abstract class NewTurnMenuMixin {
    // An open menu still belongs to the old turn after a wave and your pick gets lost
    @Inject(method = "setPendingActionRequests", at = @At("TAIL"))
    private void hyperspace_wormholes$closeOldMenu(CallbackInfo ci) {
        if (Minecraft.getInstance().screen instanceof BattleGUI gui) gui.changeActionSelection(null);
    }
}
