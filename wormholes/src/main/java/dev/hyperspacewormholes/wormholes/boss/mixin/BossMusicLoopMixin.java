package dev.hyperspacewormholes.wormholes.boss.mixin;

import dev.hyperspacewormholes.wormholes.client.SeamlessLoopStream;
import java.io.IOException;
import java.util.concurrent.*;
import net.minecraft.Util;
import net.minecraft.client.sounds.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceProvider;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(SoundBufferLibrary.class)
public abstract class BossMusicLoopMixin {
    @Shadow
    @Final
    private ResourceProvider resourceManager;

    @Inject(method = "getStream", at = @At("HEAD"), cancellable = true)
    private void hyperspace_wormholes$loopAtLoopPoints(ResourceLocation location, boolean looping,
                                                        CallbackInfoReturnable<CompletableFuture<AudioStream>> cir) {
        if (!looping) return;
        SeamlessLoopStream.Loop loop = SeamlessLoopStream.getLoop(location);
        if (loop == null) return;
        cir.setReturnValue(CompletableFuture.supplyAsync(() -> {
            try {
                return new SeamlessLoopStream(resourceManager.open(location), loop);
            } catch (IOException e) {
                throw new CompletionException(e);
            }
        }, Util.nonCriticalIoPool()));
    }
}
