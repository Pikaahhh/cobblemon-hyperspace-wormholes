package dev.hyperspacewormholes.wormholes.mixin;

import java.util.Map;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.*;
import org.spongepowered.asm.mixin.gen.*;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(SoundEngine.class)
public interface SoundEngineAccessor {
    @Accessor("instanceToChannel")
    Map<SoundInstance, ChannelAccess.ChannelHandle> hyperspace_wormholes$getInstanceToChannel();

    @Invoker("calculateVolume")
    float hyperspace_wormholes$calculateVolume(SoundInstance sound);

    @Accessor("loaded")
    boolean hyperspace_wormholes$isLoaded();
}
