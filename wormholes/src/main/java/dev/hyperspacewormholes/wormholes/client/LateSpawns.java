package dev.hyperspacewormholes.wormholes.client;

import net.minecraft.Util;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** Holds packets that arrive before their entity and applies them once it spawns. */
public final class LateSpawns {
    private static final long KEEP_MILLIS = 5000;
    private static final Map<Integer, Pending> PENDING = new HashMap<>();

    private static final class Pending {
        final long since = Util.getMillis();
        final List<Consumer<Entity>> actions = new ArrayList<>();
        boolean removed;
    }

    private LateSpawns() {}

    public static void whenAdded(int id, Consumer<Entity> apply) {
        pending(id).actions.add(apply);
    }

    public static void removed(int id) {
        pending(id).removed = true;
    }

    public static void added(ClientLevel level, Entity entity) {
        Pending pending = PENDING.remove(entity.getId());
        if (pending == null || Util.getMillis() - pending.since > KEEP_MILLIS) return;
        if (pending.removed && !(entity instanceof Player)) {
            level.removeEntity(entity.getId(), Entity.RemovalReason.DISCARDED);
        } else {
            pending.actions.forEach(action -> action.accept(entity));
        }
    }

    private static Pending pending(int id) {
        long now = Util.getMillis();
        PENDING.values().removeIf(p -> now - p.since > KEEP_MILLIS);
        return PENDING.computeIfAbsent(id, i -> new Pending());
    }
}
