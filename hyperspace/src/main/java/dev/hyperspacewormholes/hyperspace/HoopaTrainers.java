package dev.hyperspacewormholes.hyperspace;

import com.cobblemon.mod.common.battles.SuccessfulBattleStart;
import dev.hyperspacewormholes.wormholes.Wormholes;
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
    private final BossParty party;

    HoopaTrainers(ServerLevel level, int island, BossDef def) {
        this.level = level;
        this.island = island;
        this.party = new BossParty(level, def, this::getPresent);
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

    List<ServerPlayer> getFighting() {
        List<ServerPlayer> here = getPresent();
        return party.getPresent().stream().filter(here::contains).toList();
    }

    boolean canAnyoneBattle() {
        return getPresent().stream().anyMatch(BossArena::canBattle);
    }

    Vec3 getNearestPos(Vec3 pos, Vec3 fallback) {
        return getPresent().stream().map(Entity::position).min(Comparator.comparingDouble(pos::distanceToSqr)).orElse(fallback);
    }

    void sendMessage(MutableComponent message) {
        for (ServerPlayer player : getPresent()) player.sendSystemMessage(message.withStyle(ChatFormatting.GOLD));
    }

    void markReady(ServerPlayer player) {
        party.markReady(player);
    }

    boolean areAllReady() {
        return party.areAllReady();
    }

    void startFighting() {
        party.startFighting();
        Hyperspace.LOGGER.debug("[hoopa] island {}: opening for {} trainers", island, party.count());
    }

    void teleportToSeats(HoopaSpots spots, Boss boss) {
        double[] sides = SIDES[party.count() - 1];
        for (ServerPlayer player : getFighting()) {
            double side = sides[party.getNumber(player.getUUID())];
            Vec3 pos = spots.findGroundPos(TRAINER_DISTANCE, side, 6);
            player.teleportTo(level, pos.x, pos.y, pos.z, Set.of(), HoopaFeed.getYawTo(pos, spots.hoopaPos), 0f);
            Vec3 pokemonPos = spots.findGroundPos(POKEMON_DISTANCE, side * BossArena.POKEMON_SPREAD, 6);
            boss.reserveSendOutSpot(player.getUUID(), pokemonPos);
        }
    }

    boolean joinBattle(Boss boss) {
        List<ServerPlayer> players = getFighting();
        if (players.isEmpty()) return false;
        Bosses.checkHardMode(boss, players.getFirst(), Wormholes.HOOPA_BEATEN);
        boolean joined = false;
        for (ServerPlayer player : players) {
            if (boss.join(player, null) instanceof SuccessfulBattleStart) joined = true;
        }
        return joined;
    }
}
