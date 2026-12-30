package dev.hyperspacewormholes.wormholes.mixin;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(SoundEvent.class)
public abstract class BattleSoundRangeMixin {
    private static final float HEARING_RANGE = 48;

    @Inject(method = "getRange", at = @At("RETURN"), cancellable = true)
    private void hyperspace_wormholes$battleSoundRange(CallbackInfoReturnable<Float> cir) {
        ResourceLocation id = ((SoundEvent) (Object) this).getLocation();
        if (id.getNamespace().equals("cobblemon") && id.getPath().matches("(move|impact|status)\\..*|pokemon\\.(.*\\.)?cry")) {
            cir.setReturnValue(Math.max(cir.getReturnValueF(), HEARING_RANGE));
        }
    }
}
