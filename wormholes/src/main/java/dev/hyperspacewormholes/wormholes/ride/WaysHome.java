package dev.hyperspacewormholes.wormholes.ride;

import dev.hyperspacewormholes.wormholes.entity.WormholeEntity;
import java.util.*;
import java.util.stream.Collectors;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.world.level.ChunkPos;

public final class WaysHome {
    private static final int FLASH_TICKS = 15;
    private static final TicketType<ChunkPos> TICKET = TicketType.create("hyperspace_wormholes_way_home",
            Comparator.comparingLong(ChunkPos::toLong));
    private static final Map<UUID, Pending> PENDING = new HashMap<>();
    private static final List<WayHome> OPEN = new ArrayList<>();

    private record Pending(HomePoint home, int ticksLeft) {}

    // More than one group can share the same Wormhole. With untilEmpty it stays for anyone in the world, not only its riders
    private record WayHome(ServerLevel level, WormholeEntity entity, ChunkPos chunk, UUID owner, Set<UUID> riders,
                           boolean untilEmpty) {
        boolean isNeeded() {
            if (untilEmpty) return !level.players().isEmpty();
            return !riders.isEmpty();
        }
    }

    static void track(WormholeEntity wormhole, HomePoint home, ServerPlayer owner, List<ServerPlayer> passengers,
                      boolean untilEmpty) {
        Set<UUID> riders = new HashSet<>(Set.of(owner.getUUID()));
        for (ServerPlayer passenger : passengers) riders.add(passenger.getUUID());
        for (UUID rider : riders) wormhole.addReturnPoint(rider, home);

        ServerLevel level = (ServerLevel) wormhole.level();
        ChunkPos chunk = wormhole.chunkPosition();
        level.getChunkSource().addRegionTicket(TICKET, chunk, 2, chunk);
        OPEN.add(new WayHome(level, wormhole, chunk, owner.getUUID(), riders, untilEmpty));
    }

    public static boolean hasOpenUntilEmpty(ServerLevel level) {
        return OPEN.stream().anyMatch(way -> way.untilEmpty() && way.level() == level);
    }

    static boolean hasOpen(ServerPlayer player) {
        return OPEN.stream().anyMatch(way -> way.level() == player.level() && way.riders().contains(player.getUUID()));
    }

    static void closeAll(ServerLevel level) {
        List<WayHome> here = OPEN.stream().filter(way -> way.level() == level).toList();
        here.forEach(way -> way.entity().discard());
        stopTracking(here);
    }

    private static void stopTracking(List<WayHome> done) {
        OPEN.removeAll(done);
        for (WayHome way : done) {
            boolean chunkInUse = OPEN.stream().anyMatch(other -> other.level() == way.level() && other.chunk().equals(way.chunk()));
            if (!chunkInUse) way.level().getChunkSource().removeRegionTicket(TICKET, way.chunk(), 2, way.chunk());
        }
    }

    public static boolean isUsedByOthers(WormholeEntity wormhole, ServerPlayer leaving) {
        for (WayHome way : OPEN) {
            if (way.entity() != wormhole) continue;
            for (ServerPlayer player : way.level().players()) {
                if (player == leaving || !way.riders().contains(player.getUUID())) continue;
                if (PENDING.containsKey(player.getUUID())) continue;
                if (player.getRootVehicle() != leaving.getRootVehicle()) return true;
            }
        }
        return false;
    }

    public static boolean wasLeftBehind(WormholeEntity wormhole, ServerPlayer player) {
        for (WayHome way : OPEN) {
            boolean driverLeft = !way.riders().contains(way.owner());
            if (way.entity() == wormhole && driverLeft && way.riders().contains(player.getUUID())) return true;
        }
        return false;
    }

    public static void onPlayerLeft(ServerPlayer player) {
        for (WayHome way : OPEN) way.riders().remove(player.getUUID());
        closeUnneeded();
    }

    private static void closeUnneeded() {
        Set<WormholeEntity> needed = OPEN.stream().filter(WayHome::isNeeded).map(WayHome::entity).collect(Collectors.toSet());
        List<WayHome> done = new ArrayList<>();
        for (WayHome way : OPEN) {
            boolean stillUsed = needed.contains(way.entity());
            if (!stillUsed) way.entity().close();
            boolean groupLeft = stillUsed && !way.isNeeded();
            if (way.entity().isRemoved() || groupLeft) done.add(way);
        }
        stopTracking(done);
    }

    public static void startGoingHome(ServerPlayer player, HomePoint home) {
        if (PENDING.containsKey(player.getUUID()) || UltraWarpRide.isRiding(player)) return;
        PENDING.put(player.getUUID(), new Pending(home, FLASH_TICKS));
        UltraWarpRide.flashScreen(player, FLASH_TICKS);
        player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.BEACON_ACTIVATE, SoundSource.NEUTRAL, 2f, 1.6f);
    }

    public static void tick(MinecraftServer server) {
        if (!OPEN.isEmpty() && server.getTickCount() % 20 == 0) {
            for (WayHome way : OPEN) way.riders().removeIf(id -> way.level().getPlayerByUUID(id) == null);
            closeUnneeded();
        }

        Map<ServerPlayer, HomePoint> leaving = new LinkedHashMap<>();
        PENDING.entrySet().removeIf(entry -> {
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            Pending pending = entry.getValue();
            if (player == null || !player.isAlive()) return true;
            entry.setValue(new Pending(pending.home(), pending.ticksLeft() - 1));
            if (pending.ticksLeft() <= 1) leaving.put(player, pending.home());
            return pending.ticksLeft() <= 1;
        });
        leaving.forEach((player, home) -> {
            for (ServerPlayer passenger : UltraWarpRide.getPassengers(player)) onPlayerLeft(passenger);
            onPlayerLeft(player);
            UltraWarpRide.sendHome(player, home);
        });
    }

    public static void onDisconnect(ServerPlayer player) {
        PENDING.remove(player.getUUID());
    }

    public static void onStopped() {
        OPEN.clear();
        PENDING.clear();
        WormholeExits.onStopped();
        StructureWormholes.onStopped();
    }
}
