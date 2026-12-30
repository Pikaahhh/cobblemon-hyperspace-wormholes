package dev.hyperspacewormholes.hyperspace.mixin;

import com.cobblemon.mod.common.client.sound.BattleMusicController;
import com.cobblemon.mod.common.client.sound.instances.BattleMusicInstance;
import dev.hyperspacewormholes.hyperspace.HyperspaceMusic;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = BattleMusicController.class, remap = false)
public abstract class BattleMusicControllerMixin {
    @Inject(method = {"initializeMusic", "switchMusic"}, at = @At("HEAD"), cancellable = true)
    private void hyperspace_wormholes$keepHyperspaceMusic(BattleMusicInstance music, CallbackInfo ci) {
        if (HyperspaceMusic.isInside() && !HyperspaceMusic.hasSong(music)) ci.cancel();
    }
}
