package dev.hyperspacewormholes.wormholes.mixin;

import dev.hyperspacewormholes.wormholes.ride.OwnEncounters;
import java.util.UUID;
import net.minecraft.network.protocol.Packet;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerList.class)
public abstract class OwnPlayerListMixin {
    @Shadow public abstract ServerPlayer getPlayer(UUID id);

    @Inject(method = "broadcast", at = @At("HEAD"), cancellable = true)
    private void hyperspace_wormholes$heard(Player except, double x, double y, double z, double range,
                                            ResourceKey<Level> dimension, Packet<?> packet, CallbackInfo ci) {
        UUID only = OwnEncounters.getCurrentOwner();
        if (only == null) return;
        ci.cancel();
        ServerPlayer player = getPlayer(only);
        if (player == null || player == except || player.level().dimension() != dimension) return;
        if (player.distanceToSqr(x, y, z) < range * range) player.connection.send(packet);
    }
}
