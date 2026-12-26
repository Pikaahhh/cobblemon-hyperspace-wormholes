package dev.hyperspacewormholes.wormholes.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.hyperspacewormholes.wormholes.ride.UltraZones;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Stops servers from kicking players for standing on an invisible floor. */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class UltraWallFloorMixin {
    @ModifyReturnValue(method = "noBlocksAround", at = @At("RETURN"))
    private boolean hyperspace_wormholes$onWall(boolean floating, Entity entity) {
        return floating && !UltraZones.onFlatWall(entity);
    }
}
