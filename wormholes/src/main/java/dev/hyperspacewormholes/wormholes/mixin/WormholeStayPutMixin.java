package dev.hyperspacewormholes.wormholes.mixin;

import dev.hyperspacewormholes.wormholes.ride.WormholeDestinations;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PathNavigation.class)
public abstract class WormholeStayPutMixin {
    @Shadow @Final protected Mob mob;
    @Shadow public abstract void stop();

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void hyperspace_wormholes$stayPut(CallbackInfo ci) {
        if (!mob.getTags().contains(WormholeDestinations.STAYS_PUT)) return;
        stop();
        ci.cancel();
    }
}
