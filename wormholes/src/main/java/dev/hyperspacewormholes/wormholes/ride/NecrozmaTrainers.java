package dev.hyperspacewormholes.wormholes.ride;

import dev.hyperspacewormholes.wormholes.boss.*;
import java.util.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

final class NecrozmaTrainers {
    private static final int MAX_PARTY = 4;
    private static final double NEARBY_RANGE = 160;

    private final ServerLevel level;
    private final Vec3 centre;
    private final Set<UUID> ready = new LinkedHashSet<>();
    private final List<UUID> fighting = new ArrayList<>();
    private UUID challenger;

    NecrozmaTrainers(ServerLevel level, Vec3 centre) {
        this.level = level;
        this.centre = centre;
    }

    void markReady(ServerPlayer player) {
        if (!BossArena.canReadyUp(player)) return;
        if (!ready.contains(player.getUUID()) && ready.size() >= MAX_PARTY) return;
        ready.add(player.getUUID());

        List<ServerPlayer> nearby = getNearby();
        BossArena.announceReady(nearby, player, ready.size(), Math.min(MAX_PARTY, nearby.size()));
    }

    boolean areAllReady() {
        List<ServerPlayer> nearby = getNearby();
        ready.removeIf(id -> nearby.stream().noneMatch(player -> player.getUUID().equals(id)));
        return !ready.isEmpty() && ready.size() >= Math.min(MAX_PARTY, nearby.size());
    }

    void startFighting() {
        fighting.clear();
        fighting.addAll(ready);
        ready.clear();
        challenger = fighting.getFirst();
    }

    void setChallenger(ServerPlayer player) {
        challenger = player.getUUID();
    }

    Vec3 getChallengerPos(Vec3 fallback) {
        Player player = level.getPlayerByUUID(challenger);
        if (player == null || !player.isAlive()) return fallback;
        return player.position();
    }

    boolean isFighting(ServerPlayer player) {
        return fighting.contains(player.getUUID());
    }

    int count() {
        return fighting.size();
    }

    void clear() {
        fighting.clear();
    }

    List<ServerPlayer> getPresent() {
        List<ServerPlayer> players = new ArrayList<>();
        for (UUID id : fighting) {
            Player player = level.getPlayerByUUID(id);
            if (player != null && player.isAlive() && !player.isSpectator()) players.add((ServerPlayer) player);
        }
        return players;
    }

    Map<ServerPlayer, NecrozmaSpots.Seat> findSeats(NecrozmaSpots spots) {
        List<NecrozmaSpots.Seat> seats = spots.findSeats(fighting.size(), fighting.indexOf(challenger));
        Map<ServerPlayer, NecrozmaSpots.Seat> found = new LinkedHashMap<>();
        for (ServerPlayer player : getPresent()) found.put(player, seats.get(fighting.indexOf(player.getUUID())));
        return found;
    }

    void playMusic(@Nullable ResourceLocation music) {
        if (music != null) getPresent().forEach(player -> Boss.playMusic(player, music));
    }

    void stopMusic() {
        getPresent().forEach(player -> Boss.playMusic(player, null));
    }

    void sendPacket(CustomPacketPayload payload) {
        getPresent().forEach(player -> Boss.sendPacket(player, payload));
    }

    void sendToNearby(CustomPacketPayload payload) {
        for (ServerPlayer player : level.players()) {
            if (isNearby(player)) Boss.sendPacket(player, payload);
        }
    }

    private List<ServerPlayer> getNearby() {
        return level.getPlayers(player -> !player.isSpectator() && player.isAlive() && isNearby(player));
    }

    private boolean isNearby(ServerPlayer player) {
        return player.distanceToSqr(centre) <= NEARBY_RANGE * NEARBY_RANGE;
    }
}
