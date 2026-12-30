package dev.hyperspacewormholes.wormholes.mixin;

import dev.hyperspacewormholes.wormholes.ride.OwnEncounters;
import java.util.Objects;
import net.minecraft.world.entity.ExperienceOrb;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ExperienceOrb.class)
public abstract class OwnOrbMixin {
    @Inject(method = "canMerge(Lnet/minecraft/world/entity/ExperienceOrb;II)Z", at = @At("HEAD"), cancellable = true)
    private static void hyperspace_wormholes$sameOwner(ExperienceOrb orb, int id, int value,
                                                       CallbackInfoReturnable<Boolean> cir) {
        if (!Objects.equals(OwnEncounters.getOwner(orb), OwnEncounters.getCurrentOwner())) cir.setReturnValue(false);
    }
}
