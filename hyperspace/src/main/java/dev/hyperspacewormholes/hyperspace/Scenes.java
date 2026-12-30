package dev.hyperspacewormholes.hyperspace;

import java.util.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.Nullable;

public class Scenes {
    // Scene entities get saved with the world like any other. If the game closes halfway through a scene they still
    // have the tag when they load again, but they're not in here
    private static final Set<UUID> spawned = new HashSet<>();
    private static final List<DelayedTask> delayedTasks = new ArrayList<>();
    private static int ticks;

    private record DelayedTask(int runAt, Runnable action) {}

    static void register() {
        ServerTickEvents.START_SERVER_TICK.register(server -> ticks++);
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (DelayedTask task : List.copyOf(delayedTasks)) {
                if (task.runAt > ticks) continue;
                delayedTasks.remove(task);
                task.action.run();
            }
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> delayedTasks.clear());
    }

    static void removeLeftovers(String tag) {
        ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
            if (entity.getTags().contains(tag) && !spawned.contains(entity.getUUID())) entity.discard();
        });
    }

    static void runLater(int delay, Runnable action) {
        if (delay == 0) action.run();
        else delayedTasks.add(new DelayedTask(ticks + delay, action));
    }

    static <T extends Entity> T trackEntity(T entity, String tag) {
        entity.addTag(tag);
        spawned.add(entity.getUUID());
        return entity;
    }

    static <T extends Entity> T spawn(ServerLevel level, T entity, String tag) {
        level.addFreshEntity(trackEntity(entity, tag));
        return entity;
    }

    static void remove(@Nullable Entity entity) {
        if (entity == null) return;
        spawned.remove(entity.getUUID());
        entity.discard();
    }
}
