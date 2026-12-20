package dev.hyperspacewormholes.wormholes.ride;

import dev.hyperspacewormholes.wormholes.entity.WormholeEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.ChunkPos;
import org.jetbrains.annotations.Nullable;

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

/**
 * The ways home left where wormholes come out. Walk into one and you go back to where you started. Each one closes
 * after a while or when nobody's around. Several players' ways home on one spot share one wormhole.
 */
public final class WaysHome {
    private static final int FLASH_TICKS = 15;
    private static final double CLOSE_RANGE = 128;
    private static final int CHECK_INTERVAL = 20;

    private record Pending(HomePoint home, int ticksLeft) {}

    /**
     * kept means its chunk is held loaded. group is the rider and their passengers, or empty for someone who came alone. In
     * our dimensions a group's way home stays open until the last of them has left, however old or far away it is.
     */
    private record Open(ServerLevel level, WormholeEntity entity, long closesAt, UUID owner, boolean untilEmpty, boolean kept, ChunkPos chunk,
                        Set<UUID> group) {}

    private static final TicketType<ChunkPos> KEEP_OPEN = TicketType.create("hyperspace_wormholes_way_home", Comparator.comparingLong(ChunkPos::toLong));

    private static final Map<UUID, Pending> PENDING = new HashMap<>();
    private static final List<Open> OPEN = new ArrayList<>();

    private WaysHome() {}

    public static void track(WormholeEntity wormhole, int lifetimeTicks, ServerPlayer owner, List<ServerPlayer> passengers) {
        ServerLevel level = (ServerLevel) wormhole.level();
        ChunkPos chunk = wormhole.chunkPosition();
        boolean kept = !passengers.isEmpty() && UltraDimensions.isUltra(level);
        if (kept) {
            wormhole.setLifetime(0);
            level.getChunkSource().addRegionTicket(KEEP_OPEN, chunk, 2, chunk);
        }
        OPEN.add(new Open(level, wormhole, level.getGameTime() + lifetimeTicks, owner.getUUID(), false, kept, chunk,
                group(owner, passengers)));
    }

    private static Set<UUID> group(ServerPlayer owner, List<ServerPlayer> passengers) {
        if (passengers.isEmpty()) return Set.of();
        Set<UUID> group = new HashSet<>();
        group.add(owner.getUUID());
        for (ServerPlayer p : passengers) group.add(p.getUUID());
        return group;
    }

    public static void trackUntilEmpty(WormholeEntity wormhole, ServerPlayer owner, List<ServerPlayer> passengers) {
        ServerLevel level = (ServerLevel) wormhole.level();
        ChunkPos chunk = wormhole.chunkPosition();
        level.getChunkSource().addRegionTicket(KEEP_OPEN, chunk, 2, chunk);
        OPEN.add(new Open(level, wormhole, Long.MAX_VALUE, owner.getUUID(), true, true, chunk, group(owner, passengers)));
    }

    public static boolean hasOpenUntilEmpty(ServerLevel level) {
        return OPEN.stream().anyMatch(open -> open.untilEmpty() && open.level() == level);
    }

    private static void forget(Open open) {
        if (!open.kept()) return;
        boolean kept = OPEN.stream().anyMatch(other -> other != open && other.kept() && other.level() == open.level()
                && other.chunk().equals(open.chunk()));
        if (!kept) open.level().getChunkSource().removeRegionTicket(KEEP_OPEN, open.chunk(), 2, open.chunk());
    }

    /** Whether anyone from this one's group is still there, apart from the player leaving and whoever rides with them. */
    private static boolean othersHere(Open open, @Nullable ServerPlayer leaving) {
        for (ServerPlayer p : open.level().players()) {
            if (p == leaving || !open.group().contains(p.getUUID()) || PENDING.containsKey(p.getUUID())) continue;
            if (leaving == null || p.getRootVehicle() != leaving.getRootVehicle()) return true;
        }
        return false;
    }

    /** Whether someone else from the same trip still needs this way home after this player goes through. */
    public static boolean othersStay(WormholeEntity wormhole, ServerPlayer leaving) {
        return OPEN.stream().anyMatch(open -> open.entity() == wormhole && othersHere(open, leaving));
    }

    /** Whether this player came as a passenger and their rider has left, so they can go home without a mount. */
    public static boolean leftBehind(WormholeEntity wormhole, ServerPlayer player) {
        return OPEN.stream().anyMatch(open -> open.entity() == wormhole && open.group().contains(player.getUUID())
                && !open.owner().equals(player.getUUID()) && open.level().getPlayerByUUID(open.owner()) == null);
    }

    /** Whether this one's wormhole is also the way home of a group that's still there. */
    private static boolean neededByOthers(Open open) {
        return OPEN.stream().anyMatch(other -> other != open && other.entity() == open.entity() && other.kept()
                && (other.untilEmpty() ? !other.level().players().isEmpty() : othersHere(other, null)));
    }

    /** Closes the ways home this player opened, unless someone who came with them is still there. */
    public static void closeFor(ServerPlayer player) {
        for (Iterator<Open> it = OPEN.iterator(); it.hasNext(); ) {
            Open open = it.next();
            if (!open.owner().equals(player.getUUID()) || othersHere(open, player)) continue;
            it.remove();
            forget(open);
            if (!open.entity().isRemoved() && !neededByOthers(open)) open.entity().close();
        }
    }

    private static void checkOpen(MinecraftServer server) {
        if (OPEN.isEmpty() || server.getTickCount() % CHECK_INTERVAL != 0) return;
        for (Iterator<Open> it = OPEN.iterator(); it.hasNext(); ) {
            Open open = it.next();
            WormholeEntity entity = open.entity();
            if (entity.isRemoved()) {
                it.remove();
                forget(open);
                continue;
            }
            if (open.kept() && !open.untilEmpty() && othersHere(open, null)) continue;
            boolean expired = open.level().getGameTime() >= open.closesAt();
            boolean abandoned = open.untilEmpty() ? open.level().players().isEmpty()
                    : !open.level().hasNearbyAlivePlayer(entity.getX(), entity.getY(), entity.getZ(), CLOSE_RANGE);
            if (expired || abandoned) {
                it.remove();
                forget(open);
                if (!neededByOthers(open)) entity.close();
            }
        }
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
            Map.Entry<UUID, Pending> e = it.next();
            ServerPlayer player = server.getPlayerList().getPlayer(e.getKey());
            Pending pending = e.getValue();
            boolean gone = player == null || !player.isAlive();
            if (!gone && pending.ticksLeft() > 1) {
                e.setValue(new Pending(pending.home(), pending.ticksLeft() - 1));
                continue;
            }
            it.remove();
            if (!gone) due.put(player, pending.home());
        }
        due.forEach(UltraWarpRide::sendHome);
    }

    public static void onDisconnect(ServerPlayer player) {
        PENDING.remove(player.getUUID());
    }
}
