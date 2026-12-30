package dev.hyperspacewormholes.wormholes.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.*;
import dev.hyperspacewormholes.wormholes.client.*;
import java.util.ArrayList;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.*;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.Mixin;

// Vanilla stops every sound when you change dimension
@Mixin(Minecraft.class)
public abstract class MinecraftLevelChangeSoundMixin {
    @WrapOperation(method = "updateScreenAndTick",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/sounds/SoundManager;stop()V"))
    private void hyperspace_wormholes$keepWarpMusic(SoundManager soundManager, Operation<Void> original) {
        SoundInstance music = UltraWormholeMusic.getCurrent();
        if (!soundManager.isActive(music)) {
            original.call(soundManager);
            return;
        }
        UltraWormholeMusic.stopVanilla();
        SoundInstance theme = UltraWorldMusic.getCurrent();
        SoundEngine engine = ((SoundManagerAccessor) soundManager).hyperspace_wormholes$getSoundEngine();
        var channels = ((SoundEngineAccessor) engine).hyperspace_wormholes$getInstanceToChannel();
        for (SoundInstance sound : new ArrayList<>(channels.keySet())) {
            if (sound != music && sound != theme) soundManager.stop(sound);
        }
    }
}
