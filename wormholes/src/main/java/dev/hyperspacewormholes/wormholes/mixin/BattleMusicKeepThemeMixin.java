package dev.hyperspacewormholes.wormholes.mixin;

import com.cobblemon.mod.common.client.sound.BattleMusicController;
import com.cobblemon.mod.common.client.sound.instances.BattleMusicInstance;
import dev.hyperspacewormholes.wormholes.client.UltraWorldMusic;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Lets an Ultra world's own theme play on through battles that have no song of their own. */
@Mixin(value = BattleMusicController.class, remap = false)
public abstract class BattleMusicKeepThemeMixin {
    @Inject(method = "initializeMusic", at = @At("HEAD"), cancellable = true)
    private void hyperspace_wormholes$keepTheme(BattleMusicInstance newMusic, CallbackInfo ci) {
        if (UltraWorldMusic.keepsThemeOver(newMusic)) ci.cancel();
    }
}
