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
    private static final Map<Integer, Pending> PENDING = new HashMap<>();

    private static final class Pending {
        final long createdAt = Util.getMillis();
        final List<Consumer<Entity>> actions = new ArrayList<>();
        boolean removed;

        boolean isExpired() {
            return Util.getMillis() - createdAt > MAX_WAIT_MILLIS;
        }
    }

    public static void runWhenAdded(int id, Consumer<Entity> apply) {
        getPending(id).actions.add(apply);
    }

    public static void onRemoved(int id) {
        getPending(id).removed = true;
    }

    private static Pending getPending(int id) {
        PENDING.values().removeIf(Pending::isExpired);
        return PENDING.computeIfAbsent(id, i -> new Pending());
    }

    public static void onAdded(ClientLevel level, Entity entity) {
        Pending pending = PENDING.remove(entity.getId());
        if (pending == null || pending.isExpired()) return;
        if (pending.removed && !(entity instanceof Player)) {
            level.removeEntity(entity.getId(), Entity.RemovalReason.DISCARDED);
        } else {
            pending.actions.forEach(action -> action.accept(entity));
        }
    }
}
