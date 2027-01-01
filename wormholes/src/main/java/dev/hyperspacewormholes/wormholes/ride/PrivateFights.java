package dev.hyperspacewormholes.wormholes.ride;

import com.cobblemon.mod.common.api.battles.model.PokemonBattle;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.Nullable;

// Boss fights only the player in them can see, and which boss each of them is fighting
public final class PrivateFights {
    private static final Map<UUID, PokemonEntity> BOSSES = new ConcurrentHashMap<>();

    private PrivateFights() {}

    public static void set(MinecraftServer server, Map<UUID, PokemonEntity> bosses) {
        if (BOSSES.equals(bosses)) return;
        Map<Entity, ServerLevel> changed = findEverythingInFights(server);
        BOSSES.clear();
        BOSSES.putAll(bosses);
        changed.putAll(findEverythingInFights(server));
        changed.forEach(OwnEncounters::retrack);
    }

    static void clear() {
        BOSSES.clear();
    }

    static boolean isEmpty() {
        return BOSSES.isEmpty();
    }

    static boolean isFighting(@Nullable UUID player) {
        return player != null && BOSSES.containsKey(player);
    }

    static @Nullable UUID getFighterInBattle(PokemonBattle battle) {
        for (UUID player : battle.getPlayerUUIDs()) {
            if (isFighting(player)) return player;
        }
        return null;
    }

    static @Nullable UUID getFighterAgainst(Entity boss) {
        for (Map.Entry<UUID, PokemonEntity> fight : BOSSES.entrySet()) {
            if (fight.getValue() == boss) return fight.getKey();
        }
        return null;
    }

    private static Map<Entity, ServerLevel> findEverythingInFights(MinecraftServer server) {
        Map<Entity, ServerLevel> found = new HashMap<>();
        if (BOSSES.isEmpty()) return found;
        for (ServerLevel level : server.getAllLevels()) {
            for (Entity entity : level.getAllEntities()) {
                if (isFighting(OwnEncounters.getOnlyViewer(entity))) found.put(entity, level);
            }
        }
        return found;
    }
}
