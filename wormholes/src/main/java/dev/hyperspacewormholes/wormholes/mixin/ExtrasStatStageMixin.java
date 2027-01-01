package dev.hyperspacewormholes.wormholes.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import dev.hyperspacewormholes.wormholes.client.BossHud;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Pseudo
@Mixin(targets = "name.modid.client.StatStageRenderer", remap = false)
public class ExtrasStatStageMixin {
    @Inject(method = "renderTopTileClassicStatsStrip", at = @At("HEAD"), cancellable = true, require = 0)
    private static void hyperspace_wormholes$hideBossStrip(CallbackInfo ci, @Local(argsOnly = true, ordinal = 0) boolean isPlayer) {
        if (!isPlayer && BossHud.isShowing()) ci.cancel();
    }

    @Inject(method = "renderStats", at = @At("HEAD"), cancellable = true, require = 0)
    private static void hyperspace_wormholes$hideBossStats(CallbackInfoReturnable<Integer> cir,
                                                           @Local(argsOnly = true, ordinal = 0) boolean isOpponent) {
        if (isOpponent && BossHud.isShowing()) cir.setReturnValue(0);
    }
}
