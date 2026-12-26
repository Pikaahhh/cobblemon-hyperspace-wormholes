package dev.hyperspacewormholes.wormholes.ride;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.entity.EntityTypeTest;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Keeps wormhole Pokemon around until everyone has left the area, then removes them. */
public final class UltraStays {
    private static final String TAG = "hyperspace_wormholes.ultra_space";
    private static final String VISIT_TAG = "hyperspace_wormholes.ultra_visit.";
    private static final int SWEEP_EVERY = 100;

    private static final Map<ResourceKey<Level>, Integer> VISITS = new HashMap<>();
    private static final Set<ResourceKey<Level>> OCCUPIED = new HashSet<>();

    private record Stay(ResourceKey<Level> world, UUID player) {}

    private static final Map<Stay, Integer> OWN_VISITS = new HashMap<>();

    private UltraStays() {}

    public static void register() {
        ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.register((player, origin, destination) ->
                onLeave(origin, player));
        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> {
            if (oldPlayer.serverLevel() != newPlayer.serverLevel()) onLeave(oldPlayer.serverLevel(), oldPlayer);
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            ServerPlayer player = handler.getPlayer();
            ServerLevel level = player.serverLevel();
            server.execute(() -> onLeave(level, player));
        });
        ServerEntityEvents.ENTITY_LOAD.register(UltraStays::onLoad);
        ServerTickEvents.END_SERVER_TICK.register(UltraStays::sweep);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            VISITS.clear();
            OWN_VISITS.clear();
            OCCUPIED.clear();
        });
    }

    static void keep(ServerLevel level, PokemonEntity entity) {
        if (!UltraDimensions.isUltra(level)) return;
        entity.setPersistenceRequired();
        entity.addTag(TAG);
        entity.addTag(visitTag(level, OwnEncounters.owner(entity)));
    }

    private static String visitTag(ServerLevel level, @Nullable UUID owner) {
        String visit = VISIT_TAG + VISITS.getOrDefault(level.dimension(), 0);
        return owner == null ? visit : visit + "." + OWN_VISITS.getOrDefault(new Stay(level.dimension(), owner), 0);
    }

    static void startNewVisit(ServerLevel level, UUID owner) {
        OWN_VISITS.merge(new Stay(level.dimension(), owner), 1, Integer::sum);
        for (PokemonEntity pokemon : OwnEncounters.loaded()) {
            if (pokemon.level() == level && owner.equals(OwnEncounters.owner(pokemon)) && isStale(pokemon)) pokemon.discard();
        }
    }

    private static boolean empty(ServerLevel level, @Nullable ServerPlayer leaving) {
        return level.players().stream().noneMatch(player -> player != leaving);
    }

    private static void onLeave(ServerLevel level, ServerPlayer leaving) {
        if (!UltraDimensions.isUltra(level)) return;
        startNewVisit(level, leaving.getUUID());
        if (empty(level, leaving)) onEmptied(level);
    }

    private static void onEmptied(ServerLevel level) {
        VISITS.merge(level.dimension(), 1, Integer::sum);
        OWN_VISITS.keySet().removeIf(stay -> stay.world() == level.dimension());
        OCCUPIED.remove(level.dimension());
        level.getEntities(EntityTypeTest.forClass(PokemonEntity.class), UltraStays::isStale).forEach(Entity::discard);
    }

    private static boolean isStale(PokemonEntity pokemon) {
        if (!pokemon.getTags().contains(TAG) || pokemon.getOwnerUUID() != null || pokemon.isBattling()) return false;
        return !pokemon.getTags().contains(visitTag((ServerLevel) pokemon.level(), OwnEncounters.owner(pokemon)));
    }

    private static void onLoad(Entity entity, ServerLevel level) {
        if (entity instanceof PokemonEntity pokemon && UltraDimensions.isUltra(level) && isStale(pokemon)) pokemon.discard();
    }

    private static void sweep(MinecraftServer server) {
        if (server.getTickCount() % SWEEP_EVERY != 0) return;
        for (PokemonEntity pokemon : OwnEncounters.loaded()) {
            if (!(pokemon.level() instanceof ServerLevel level) || !UltraDimensions.isUltra(level)) continue;
            UUID owner = OwnEncounters.owner(pokemon);
            if (owner != null && level.getPlayerByUUID(owner) == null && !pokemon.isBattling()) startNewVisit(level, owner);
            if (!pokemon.isRemoved() && isStale(pokemon)) pokemon.discard();
        }
        for (ServerLevel level : server.getAllLevels()) {
            if (!UltraDimensions.isUltra(level)) continue;
            if (!empty(level, null)) {
                OCCUPIED.add(level.dimension());
            } else if (OCCUPIED.contains(level.dimension())) {
                onEmptied(level);
            }
        }
    }
}
