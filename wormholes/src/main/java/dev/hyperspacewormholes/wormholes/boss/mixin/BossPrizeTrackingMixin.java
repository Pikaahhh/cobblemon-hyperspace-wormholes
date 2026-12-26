package dev.hyperspacewormholes.wormholes.boss.mixin;

import dev.hyperspacewormholes.wormholes.ride.OwnEncounters;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Hides a player's own Pokemon from everyone else. */
@Mixin(Entity.class)
public abstract class BossPrizeTrackingMixin {
    @Inject(method = "broadcastToPlayer", at = @At("HEAD"), cancellable = true)
    private void hyperspace_wormholes$ownPrizeOnly(ServerPlayer player, CallbackInfoReturnable<Boolean> cir) {
        if (OwnEncounters.hiddenFrom((Entity) (Object) this, player)) cir.setReturnValue(false);
    }
}
