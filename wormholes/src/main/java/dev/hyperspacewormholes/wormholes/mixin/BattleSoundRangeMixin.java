package dev.hyperspacewormholes.wormholes.mixin;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The server only sends a sound to players within the event's range, 16 blocks by default, so anyone further
 * away from a battle would hear nothing.
 */
@Mixin(SoundEvent.class)
public abstract class BattleSoundRangeMixin {
    private static final float HEARING = 48;

    @Inject(method = "getRange", at = @At("RETURN"), cancellable = true)
    private void hyperspace_wormholes$battleSoundRange(float volume, CallbackInfoReturnable<Float> cir) {
        ResourceLocation id = ((SoundEvent) (Object) this).getLocation();
        if (!id.getNamespace().equals("cobblemon")) return;
        String path = id.getPath();
        if (path.startsWith("move.") || path.startsWith("impact.") || path.startsWith("status.")
                || path.startsWith("pokemon.") && path.endsWith(".cry")) {
            cir.setReturnValue(Math.max(cir.getReturnValueF(), HEARING));
        }
    }
}
