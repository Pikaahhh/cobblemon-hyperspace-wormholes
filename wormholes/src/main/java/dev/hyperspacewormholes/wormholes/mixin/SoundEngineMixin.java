package dev.hyperspacewormholes.wormholes.mixin;

import com.llamalad7.mixinextras.injector.*;
import com.llamalad7.mixinextras.sugar.Local;
import dev.hyperspacewormholes.wormholes.client.RideHush;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(SoundEngine.class)
public abstract class SoundEngineMixin {
    @ModifyReturnValue(method = "calculateVolume(Lnet/minecraft/client/resources/sounds/SoundInstance;)F", at = @At("RETURN"))
    private float hyperspace_wormholes$hush(float volume, SoundInstance sound) {
        return volume * RideHush.getVolume(sound);
    }

    @ModifyExpressionValue(method = "play(Lnet/minecraft/client/resources/sounds/SoundInstance;)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/sounds/SoundEngine;calculateVolume(FLnet/minecraft/sounds/SoundSource;)F"))
    private float hyperspace_wormholes$hushNew(float volume, @Local(argsOnly = true) SoundInstance sound) {
        return volume * RideHush.getVolume(sound);
    }
}
