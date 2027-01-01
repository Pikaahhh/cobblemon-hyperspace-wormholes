package dev.hyperspacewormholes.wormholes.boss;

import java.util.*;
import java.util.function.Supplier;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

public final class BossParty {
    private static final int SEATS = 4;

    private final ServerLevel level;
    private final int maxTrainers;
    private final Supplier<List<ServerPlayer>> nearby;
    private final Set<UUID> ready = new LinkedHashSet<>();
    private final List<UUID> fighting = new ArrayList<>();

    public BossParty(ServerLevel level, BossDef def, Supplier<List<ServerPlayer>> nearby) {
        this.level = level;
        this.maxTrainers = Math.min(SEATS, def.getMaxTrainers());
        this.nearby = nearby;
    }

    public void markReady(ServerPlayer player) {
        if (ready.contains(player.getUUID()) || ready.size() >= maxTrainers || !BossArena.canReadyUp(player)) return;
        ready.add(player.getUUID());
        BossArena.announceReady(nearby.get(), player, ready.size(), Math.min(maxTrainers, getAble().size()));
    }

    public boolean areAllReady() {
        List<UUID> able = getAble().stream().map(Entity::getUUID).toList();
        ready.retainAll(able);
        return !ready.isEmpty() && ready.size() >= Math.min(maxTrainers, able.size());
    }

    private List<ServerPlayer> getAble() {
        return nearby.get().stream().filter(BossArena::canBattle).toList();
    }

    public void startFighting() {
        fighting.clear();
        fighting.addAll(ready);
        ready.clear();
    }

    public void clear() {
        fighting.clear();
    }

    public boolean isFighting(ServerPlayer player) {
        return fighting.contains(player.getUUID());
    }

    public int getNumber(UUID player) {
        return fighting.indexOf(player);
    }

    public int count() {
        return fighting.size();
    }

    public List<ServerPlayer> getPresent() {
        List<ServerPlayer> players = new ArrayList<>();
        for (UUID id : fighting) {
            Player player = level.getPlayerByUUID(id);
            if (player != null && player.isAlive() && !player.isSpectator()) players.add((ServerPlayer) player);
        }
        return players;
    }
}
