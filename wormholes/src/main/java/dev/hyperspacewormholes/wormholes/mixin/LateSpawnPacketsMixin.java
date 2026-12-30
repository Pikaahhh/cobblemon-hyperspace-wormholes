package dev.hyperspacewormholes.wormholes.mixin;

import dev.hyperspacewormholes.wormholes.client.LateSpawns;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.*;
import net.minecraft.network.protocol.game.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
public abstract class LateSpawnPacketsMixin {
    @Shadow private ClientLevel level;
    @Shadow public abstract void handleSetEntityPassengersPacket(ClientboundSetPassengersPacket packet);

    @Inject(method = "handleSetEntityData", at = @At("TAIL"))
    private void hyperspace_wormholes$keepData(ClientboundSetEntityDataPacket packet, CallbackInfo ci) {
        if (level.getEntity(packet.id()) == null) {
            LateSpawns.runWhenAdded(packet.id(), entity -> entity.getEntityData().assignValues(packet.packedItems()));
        }
    }

    @Inject(method = "handleSetEntityPassengersPacket", at = @At("HEAD"), cancellable = true)
    private void hyperspace_wormholes$keepRiders(ClientboundSetPassengersPacket packet, CallbackInfo ci) {
        // Vanilla calls this again on the main thread
        if (!Minecraft.getInstance().isSameThread() || level.getEntity(packet.getVehicle()) != null) return;
        LateSpawns.runWhenAdded(packet.getVehicle(), vehicle -> handleSetEntityPassengersPacket(packet));
        ci.cancel();
    }

    @Inject(method = "handleRemoveEntities", at = @At("HEAD"))
    private void hyperspace_wormholes$keepRemovals(ClientboundRemoveEntitiesPacket packet, CallbackInfo ci) {
        if (!Minecraft.getInstance().isSameThread()) return;
        packet.getEntityIds().forEach(id -> {
            if (level.getEntity(id) == null) LateSpawns.onRemoved(id);
        });
    }
}
