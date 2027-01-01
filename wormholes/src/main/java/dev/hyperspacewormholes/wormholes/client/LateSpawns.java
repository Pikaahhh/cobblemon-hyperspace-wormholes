package dev.hyperspacewormholes.wormholes.client;

import java.util.*;
import java.util.function.Consumer;
import net.minecraft.Util;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

// Packets can get here before their entity and have to wait for it
public final class LateSpawns {
    private static final int MAX_WAIT_MILLIS = 5000;
    // Short, or coming straight back to a world would remove everything you left there
    private static final int REMOVAL_WAIT_MILLIS = 1000;
    private static final Map<Integer, Pending> PENDING = new HashMap<>();

    private static final class Pending {
        final long createdAt = Util.getMillis();
        final List<Consumer<Entity>> actions = new ArrayList<>();
        long removedAt = Long.MIN_VALUE / 2;

        boolean isExpired() {
            return Util.getMillis() - createdAt > MAX_WAIT_MILLIS;
        }

        boolean isRemoved() {
            return Util.getMillis() - removedAt < REMOVAL_WAIT_MILLIS;
        }
    }

    public static void runWhenAdded(int id, Consumer<Entity> apply) {
        getPending(id).actions.add(apply);
    }

    public static void onRemoved(int id) {
        Pending pending = getPending(id);
        pending.actions.clear();
        pending.removedAt = Util.getMillis();
    }

    private static Pending getPending(int id) {
        PENDING.values().removeIf(Pending::isExpired);
        return PENDING.computeIfAbsent(id, i -> new Pending());
    }

    public static void onAdded(ClientLevel level, Entity entity) {
        Pending pending = PENDING.remove(entity.getId());
        if (pending == null || pending.isExpired()) return;
        if (pending.isRemoved() && !(entity instanceof Player)) {
            level.removeEntity(entity.getId(), Entity.RemovalReason.DISCARDED);
        } else {
            pending.actions.forEach(action -> action.accept(entity));
        }
    }
}
