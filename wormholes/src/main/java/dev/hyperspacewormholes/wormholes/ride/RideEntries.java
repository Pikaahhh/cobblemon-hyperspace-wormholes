package dev.hyperspacewormholes.wormholes.ride;

import dev.hyperspacewormholes.wormholes.network.*;
import java.util.*;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

public final class RideEntries {
    public static final int DELAY_TICKS = 10;
    private static final int FLASH_TICKS = 8;
    private static final Map<UUID, PendingEntry> PENDING = new LinkedHashMap<>();

    private record PendingEntry(Vec3 returnPos, float returnYaw, @Nullable WormholeOrder order, boolean commanded,
                                ResourceKey<Level> dimension, List<UUID> flashed, int startAt) {}

    static boolean isEntering(ServerPlayer player) {
        return PENDING.containsKey(player.getUUID());
    }

    public static void enter(ServerPlayer player, Vec3 returnPos, float returnYaw, @Nullable WormholeOrder order, boolean commanded) {
        List<UUID> flashed = new ArrayList<>();
        for (ServerPlayer rider : UltraWarpRide.getRiders(player)) {
            flashed.add(rider.getUUID());
            PacketDistributor.sendToPlayer(rider, RideMusicPayload.INSTANCE);
        }
        UltraWarpRide.flashScreen(player, FLASH_TICKS);
        int startAt = player.server.getTickCount() + DELAY_TICKS;
        PENDING.put(player.getUUID(),
                new PendingEntry(returnPos, returnYaw, order, commanded, player.level().dimension(), flashed, startAt));
    }

    static void tick(MinecraftServer server) {
        for (UUID id : List.copyOf(PENDING.keySet())) {
            if (server.getTickCount() < PENDING.get(id).startAt()) continue;
            PendingEntry entry = PENDING.remove(id);
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player != null && player.isAlive() && !UltraWarpRide.isRiding(player) && UltraWarpRide.isDriving(player)
                    && player.level().dimension() == entry.dimension()) {
                UltraWarpRide.startRide(player, entry.returnPos(), entry.returnYaw(), entry.order(), entry.commanded());
            }
            clearWhiteScreen(server, entry);
        }
    }

    private static void clearWhiteScreen(MinecraftServer server, PendingEntry entry) {
        for (UUID playerId : entry.flashed()) {
            ServerPlayer player = server.getPlayerList().getPlayer(playerId);
            if (player != null && !UltraWarpRide.isRiding(player)) PacketDistributor.sendToPlayer(player, RideEndPayload.INSTANCE);
        }
    }

    static void onDisconnect(ServerPlayer player) {
        PendingEntry entry = PENDING.remove(player.getUUID());
        if (entry == null) return;
        entry.flashed().remove(player.getUUID());
        clearWhiteScreen(player.server, entry);
    }
}
