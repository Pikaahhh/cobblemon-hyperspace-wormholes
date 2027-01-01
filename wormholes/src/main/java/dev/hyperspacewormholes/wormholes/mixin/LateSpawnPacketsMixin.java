package dev.hyperspacewormholes.wormholes.mixin;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import dev.hyperspacewormholes.wormholes.client.LateSpawns;
import dev.hyperspacewormholes.wormholes.ride.UltraWarpRules;
import java.util.Arrays;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.*;
import net.minecraft.network.protocol.game.*;
import net.minecraft.world.entity.Entity;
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
        if (!Minecraft.getInstance().isSameThread()) return;
        Entity mount = level.getEntity(packet.getVehicle());
        if (mount != null) {
            // Vanilla takes everyone off and puts them back on even if nobody moved, and they flicker.
            // If someone lost their seat they do need to get back on, or they ride inside the Pokemon
            int[] riders = mount.getPassengers().stream().mapToInt(Entity::getId).toArray();
            boolean isSame = Arrays.equals(riders, packet.getPassengers());
            if (isSame && UltraWarpRules.inWarp(mount) && hyperspace_wormholes$isEveryoneSeated(mount)) ci.cancel();
            return;
        }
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

    @Unique
    private static boolean hyperspace_wormholes$isEveryoneSeated(Entity mount) {
        if (!(mount instanceof PokemonEntity pokemon)) return true;
        return pokemon.getPassengers().stream().allMatch(rider -> pokemon.getSeatForPassenger(rider) != null);
    }
}
