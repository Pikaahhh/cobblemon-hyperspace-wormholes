package dev.hyperspacewormholes.wormholes.client;

import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.sounds.*;
import net.minecraft.util.RandomSource;

abstract class LoopingSound extends AbstractTickableSoundInstance {
    LoopingSound(SoundEvent sound, SoundSource source) {
        super(sound, source, RandomSource.create());
        looping = true;
        relative = true;
        attenuation = Attenuation.NONE;
    }

    // Minecraft skips sounds that start at no volume and they'd never fade in
    @Override
    public boolean canStartSilent() {
        return true;
    }
}
