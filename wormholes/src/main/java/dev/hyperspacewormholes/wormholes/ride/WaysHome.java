package dev.hyperspacewormholes.wormholes.ride;

import dev.hyperspacewormholes.wormholes.entity.WormholeEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.ChunkPos;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** The wormholes home, which stay open until everyone who came through has left. */
public final class WaysHome {
    private static final int FLASH_TICKS = 15;
    private static final int CHECK_INTERVAL = 20;

    private record Pending(HomePoint home, int ticksLeft) {}

    private record Open(ServerLevel level, WormholeEntity entity, ChunkPos chunk, UUID owner, Set<UUID> riders, boolean untilEmpty) {
        boolean needed() {
            return untilEmpty ? !level.players().isEmpty() : !riders.isEmpty();
        }
    }

    private static final TicketType<ChunkPos> KEEP_OPEN = TicketType.create("hyperspace_wormholes_way_home",
            Comparator.comparingLong(ChunkPos::toLong));

    private static final Map<UUID, Pending> PENDING = new HashMap<>();
    private static final List<Open> OPEN = new ArrayList<>();

    private WaysHome() {}

    public static void track(WormholeEntity wormhole, ServerPlayer owner, List<ServerPlayer> passengers, boolean untilEmpty) {
        ServerLevel level = (ServerLevel) wormhole.level();
        ChunkPos chunk = wormhole.chunkPosition();
        Set<UUID> riders = new HashSet<>();
        riders.add(owner.getUUID());
        for (ServerPlayer p : passengers) riders.add(p.getUUID());
        level.getChunkSource().addRegionTicket(KEEP_OPEN, chunk, 2, chunk);
        OPEN.add(new Open(level, wormhole, chunk, owner.getUUID(), riders, untilEmpty));
    }

    public static boolean hasOpenUntilEmpty(ServerLevel level) {
        return OPEN.stream().anyMatch(open -> open.untilEmpty() && open.level() == level);
    }

    static void closeAll(ServerLevel level) {
        for (Open open : List.copyOf(OPEN)) {
            if (open.level() != level) continue;
            open.entity().discard();
            OPEN.remove(open);
            releaseChunk(open);
        }
    }

    private static void releaseChunk(Open open) {
        boolean held = OPEN.stream().anyMatch(other -> other.level() == open.level() && other.chunk().equals(open.chunk()));
        if (!held) open.level().getChunkSource().removeRegionTicket(KEEP_OPEN, open.chunk(), 2, open.chunk());
    }

    public static boolean othersStay(WormholeEntity wormhole, ServerPlayer leaving) {
        for (Open open : OPEN) {
            if (open.entity() != wormhole) continue;
            for (ServerPlayer p : open.level().players()) {
                if (p != leaving && open.riders().contains(p.getUUID()) && !PENDING.containsKey(p.getUUID())
                        && p.getRootVehicle() != leaving.getRootVehicle()) return true;
            }
        }
        return false;
    }

    public static boolean leftBehind(WormholeEntity wormhole, ServerPlayer player) {
        return OPEN.stream().anyMatch(open -> open.entity() == wormhole && open.riders().contains(player.getUUID())
                && !open.riders().contains(open.owner()));
    }

    public static void left(ServerPlayer player) {
        for (Open open : OPEN) open.riders().remove(player.getUUID());
        closeUnneeded();
    }

    private static void closeUnneeded() {
        List<Open> unneeded = OPEN.stream().filter(open -> !open.needed()).toList();
        List<Open> done = new ArrayList<>();
        for (Open open : unneeded) {
            if (OPEN.stream().anyMatch(other -> other.entity() == open.entity() && other.needed())) done.add(open);
            else open.entity().close();
        }
        for (Open open : OPEN) {
            if (open.entity().isRemoved()) done.add(open);
        }
        OPEN.removeAll(done);
        done.forEach(WaysHome::releaseChunk);
    }

    private static void checkOpen(MinecraftServer server) {
        if (OPEN.isEmpty() || server.getTickCount() % CHECK_INTERVAL != 0) return;
        for (Open open : OPEN) open.riders().removeIf(id -> open.level().getPlayerByUUID(id) == null);
        closeUnneeded();
    }

    public static void send(ServerPlayer player, HomePoint home) {
        if (PENDING.containsKey(player.getUUID()) || UltraWarpRide.isRiding(player)) return;
        PENDING.put(player.getUUID(), new Pending(home, FLASH_TICKS));
        UltraWarpRide.flash(player, FLASH_TICKS);
        player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.BEACON_ACTIVATE, SoundSource.NEUTRAL, 2f, 1.6f);
    }

    public static void tick(MinecraftServer server) {
        checkOpen(server);
        if (PENDING.isEmpty()) return;
        Map<ServerPlayer, HomePoint> due = new LinkedHashMap<>();
        for (Iterator<Map.Entry<UUID, Pending>> it = PENDING.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, Pending> entry = it.next();
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            Pending pending = entry.getValue();
            boolean gone = player == null || !player.isAlive();
            if (!gone && pending.ticksLeft() > 1) {
                entry.setValue(new Pending(pending.home(), pending.ticksLeft() - 1));
                continue;
            }
            it.remove();
            if (!gone) due.put(player, pending.home());
        }
        due.forEach((player, home) -> {
            UltraWarpRide.passengersOf(player).forEach(WaysHome::left);
            left(player);
            UltraWarpRide.sendHome(player, home);
        });
    }

    public static void onDisconnect(ServerPlayer player) {
        PENDING.remove(player.getUUID());
    }
}
