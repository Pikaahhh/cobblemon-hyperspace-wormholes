package dev.hyperspacewormholes.wormholes.mixin;

import com.cobblemon.mod.common.api.net.NetworkPacket;
import com.cobblemon.mod.common.CobblemonNetwork;
import dev.hyperspacewormholes.wormholes.ride.OwnEncounters;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value = CobblemonNetwork.class, remap = false)
public abstract class OwnPacketsMixin {
    @Inject(method = "sendPacketToPlayer", at = @At("HEAD"), cancellable = true)
    private void hyperspace_wormholes$withheld(ServerPlayer player, NetworkPacket<?> packet, CallbackInfo ci) {
        if (OwnEncounters.shouldHidePacket(player, packet)) ci.cancel();
    }
}
