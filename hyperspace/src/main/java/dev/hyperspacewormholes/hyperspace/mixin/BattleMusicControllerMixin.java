package dev.hyperspacewormholes.hyperspace.mixin;

import com.cobblemon.mod.common.client.sound.BattleMusicController;
import com.cobblemon.mod.common.client.sound.instances.BattleMusicInstance;
import dev.hyperspacewormholes.hyperspace.Hyperspace;
import dev.hyperspacewormholes.hyperspace.HyperspaceMusic;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Keeps our music playing through battles in Hyperspace, unless the battle has a song of its own. */
@Mixin(value = BattleMusicController.class, remap = false)
public abstract class BattleMusicControllerMixin {
    @Inject(method = {"initializeMusic", "switchMusic"}, at = @At("HEAD"), cancellable = true)
    private void hyperspace_wormholes$keepHyperspaceMusic(BattleMusicInstance music, CallbackInfo ci) {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null || !client.level.dimension().equals(Hyperspace.HYPERSPACE)) return;
        if (!HyperspaceMusic.hasSong(music)) ci.cancel();
    }
}
