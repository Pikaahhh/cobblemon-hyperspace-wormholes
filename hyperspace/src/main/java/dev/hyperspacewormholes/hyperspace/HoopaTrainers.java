package dev.hyperspacewormholes.hyperspace;

import dev.hyperspacewormholes.wormholes.boss.*;
import java.util.*;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

final class HoopaTrainers {
    private static final double POKEMON_DISTANCE = 15;
    private static final double TRAINER_DISTANCE = 21;
    // How far to the side everyone stands, one row for each number of trainers
    private static final double[][] SIDES = {{0}, {-3, 3}, {-5.4, 0, 5.4}, {-7.5, -2.5, 2.5, 7.5}};

    private final ServerLevel level;
    private final int island;
    private final Set<UUID> entered = new HashSet<>();
    private final List<UUID> ready = new ArrayList<>();
    private final List<UUID> seated = new ArrayList<>();

    HoopaTrainers(ServerLevel level, int island) {
        this.level = level;
        this.island = island;
    }

    void enter(UUID player) {
        entered.add(player);
    }

    boolean cameAlone(ServerPlayer player) {
        return entered.equals(Set.of(player.getUUID()));
    }

    List<ServerPlayer> getPresent() {
        Map<UUID, WorldData.Trip> trips = WorldData.get(level.getServer()).trips;
        List<ServerPlayer> players = new ArrayList<>();
        for (ServerPlayer player : level.players()) {
            WorldData.Trip trip = trips.get(player.getUUID());
            boolean isHere = trip != null && trip.island == island;
            if (isHere && player.isAlive() && !player.isSpectator()) players.add(player);
        }
        return players;
    }

    List<ServerPlayer> getAble() {
        return getPresent().stream().filter(BossArena::canBattle).toList();
    }

    Vec3 getNearestPos(Vec3 pos, Vec3 fallback) {
        return getPresent().stream().map(Entity::position).min(Comparator.comparingDouble(pos::distanceToSqr)).orElse(fallback);
    }

    void sendMessage(MutableComponent message) {
        for (ServerPlayer player : getPresent()) player.sendSystemMessage(message.withStyle(ChatFormatting.GOLD));
    }

    void markReady(ServerPlayer player) {
        if (!BossArena.canReadyUp(player) || ready.contains(player.getUUID())) return;
        ready.add(player.getUUID());
        BossArena.announceReady(getPresent(), player, ready.size(), getAble().size());
    }

    boolean areAllReady(List<ServerPlayer> able) {
        List<UUID> ableIds = able.stream().map(Entity::getUUID).toList();
        ready.retainAll(ableIds);
        return !ready.isEmpty() && ready.containsAll(ableIds);
    }

    void takeSeats() {
        seated.clear();
        seated.addAll(ready);
        Hyperspace.LOGGER.debug("[hoopa] island {}: opening for {} trainers", island, seated.size());
    }

    void teleportToSeats(HoopaSpots spots, Boss boss) {
        List<ServerPlayer> players = getPresent();
        for (ServerPlayer player : players) {
            if (!seated.contains(player.getUUID())) seated.add(player.getUUID());
        }

        double[] sides = SIDES[Math.clamp(seated.size(), 1, SIDES.length) - 1];
        for (ServerPlayer player : players) {
            double side = sides[Math.min(seated.indexOf(player.getUUID()), sides.length - 1)];
            Vec3 pos = spots.findGroundPos(TRAINER_DISTANCE, side, 6);
            player.teleportTo(level, pos.x, pos.y, pos.z, Set.of(), HoopaFeed.getYawTo(pos, spots.hoopaPos), 0f);
            Vec3 pokemonPos = spots.findGroundPos(POKEMON_DISTANCE, side * BossArena.POKEMON_SPREAD, 6);
            boss.reserveSendOutSpot(player.getUUID(), pokemonPos);
        }
    }

    void joinBattle(Boss boss) {
        for (ServerPlayer player : getPresent()) {
            if (!boss.isFighting(player) && BossArena.canBattle(player)) boss.join(player, null);
        }
    }
}
