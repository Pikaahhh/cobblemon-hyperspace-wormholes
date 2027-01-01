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
    private static final double NEARBY_RANGE = 160;

    private final ServerLevel level;
    private final Vec3 centre;
    private final BossParty party;
    private UUID challenger;

    NecrozmaTrainers(ServerLevel level, Vec3 centre, BossDef def) {
        this.level = level;
        this.centre = centre;
        this.party = new BossParty(level, def, this::getNearby);
    }

    void markReady(ServerPlayer player) {
        party.markReady(player);
    }

    boolean areAllReady() {
        return party.areAllReady();
    }

    void startFighting() {
        party.startFighting();
        challenger = getPresent().getFirst().getUUID();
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
        return party.isFighting(player);
    }

    int count() {
        return party.count();
    }

    void clear() {
        party.clear();
    }

    List<ServerPlayer> getPresent() {
        return party.getPresent();
    }

    Map<ServerPlayer, NecrozmaSpots.Seat> findSeats(NecrozmaSpots spots) {
        List<NecrozmaSpots.Seat> seats = spots.findSeats(party.count(), party.getNumber(challenger));
        Map<ServerPlayer, NecrozmaSpots.Seat> found = new LinkedHashMap<>();
        for (ServerPlayer player : getPresent()) found.put(player, seats.get(party.getNumber(player.getUUID())));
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
