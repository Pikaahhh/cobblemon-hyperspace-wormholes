package dev.hyperspacewormholes.wormholes.mixin;

import com.llamalad7.mixinextras.injector.*;
import dev.hyperspacewormholes.wormholes.ride.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Servers kick floating players, and rides and invisible floors look just like that
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class ServerGamePacketListenerMixin implements UltraWarpRules.FloatingCheck {
    @Shadow public ServerPlayer player;
    @Shadow private boolean clientIsFloating;
    @Shadow private boolean clientVehicleIsFloating;
    @Shadow private int aboveGroundTickCount;
    @Shadow private int aboveGroundVehicleTickCount;

    @ModifyReturnValue(method = "noBlocksAround", at = @At("RETURN"))
    private boolean hyperspace_wormholes$onWall(boolean floating, Entity entity) {
        return floating && !UltraZones.isOnFlatWall(entity);
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void hyperspace_wormholes$heldUp(CallbackInfo ci) {
        if (UltraWarpRide.mayFloat(player)) hyperspace_wormholes$notFloating();
    }

    @Override
    public void hyperspace_wormholes$notFloating() {
        clientIsFloating = false;
        clientVehicleIsFloating = false;
        aboveGroundTickCount = 0;
        aboveGroundVehicleTickCount = 0;
    }

    @ModifyExpressionValue(method = "handleInteract", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/network/protocol/game/ServerboundInteractPacket;getTarget(Lnet/minecraft/server/level/ServerLevel;)Lnet/minecraft/world/entity/Entity;"))
    private Entity hyperspace_wormholes$notTheirs(Entity target) {
        if (target != null && OwnEncounters.isHiddenFrom(target, player)) return null;
        return target;
    }
}
