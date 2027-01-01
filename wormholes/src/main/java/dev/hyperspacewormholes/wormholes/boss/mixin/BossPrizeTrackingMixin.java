package dev.hyperspacewormholes.wormholes.boss.mixin;

import dev.hyperspacewormholes.wormholes.ride.OwnEncounters;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({Entity.class, ServerPlayer.class})
public abstract class BossPrizeTrackingMixin {
    @Inject(method = "broadcastToPlayer", at = @At("HEAD"), cancellable = true)
    private void hyperspace_wormholes$ownPrizeOnly(ServerPlayer player, CallbackInfoReturnable<Boolean> cir) {
        if (OwnEncounters.isHiddenFrom((Entity) (Object) this, player)) cir.setReturnValue(false);
    }
}
