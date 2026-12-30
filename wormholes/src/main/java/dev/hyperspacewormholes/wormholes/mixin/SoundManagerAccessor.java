package dev.hyperspacewormholes.wormholes.mixin;

import net.minecraft.client.sounds.*;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(SoundManager.class)
public interface SoundManagerAccessor {
    @Accessor("soundEngine")
    SoundEngine hyperspace_wormholes$getSoundEngine();
}
