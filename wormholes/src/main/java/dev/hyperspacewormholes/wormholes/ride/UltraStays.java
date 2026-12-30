package dev.hyperspacewormholes.wormholes.ride;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import dev.hyperspacewormholes.wormholes.Wormholes;
import java.util.*;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

// Keeps Wormhole Pokemon around until everyone has left. Each one remembers which visit it's from and goes away once
// that's over
public final class UltraStays {
    private static final String STAY_TAG = "hyperspace_wormholes.ultra_space";
    private static final String VISIT_TAG = "hyperspace_wormholes.ultra_visit.";

    private static final int CHECK_EVERY = 100;

    private static final Map<ResourceKey<Level>, Integer> VISIT_COUNTS = new HashMap<>();
    private static final Map<PlayerVisit, Integer> PLAYER_VISIT_COUNTS = new HashMap<>();
    private static final Set<ResourceKey<Level>> OCCUPIED_WORLDS = new HashSet<>();

    private record PlayerVisit(ResourceKey<Level> world, UUID player) {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerChangedDimensionEvent event) -> {
            ServerPlayer player = (ServerPlayer) event.getEntity();
            ServerLevel origin = player.server.getLevel(event.getFrom());
            if (origin != null) onLeave(origin, player);
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.Clone event) -> {
            ServerPlayer oldPlayer = (ServerPlayer) event.getOriginal();
            if (oldPlayer.serverLevel() != event.getEntity().level()) onLeave(oldPlayer.serverLevel(), oldPlayer);
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> {
            ServerPlayer player = (ServerPlayer) event.getEntity();
            ServerLevel level = player.serverLevel();
            player.server.execute(() -> onLeave(level, player));
        });
        Wormholes.onEntityLoad((entity, level) -> {
            if (entity instanceof PokemonEntity pokemon && UltraDimensions.isUltra(level) && isStale(pokemon)) pokemon.discard();
        });
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> tick(event.getServer()));
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> {
            VISIT_COUNTS.clear();
            PLAYER_VISIT_COUNTS.clear();
            OCCUPIED_WORLDS.clear();
        });
    }

    static void keep(ServerLevel level, PokemonEntity entity) {
        if (!UltraDimensions.isUltra(level)) return;
        entity.setPersistenceRequired();
        entity.addTag(STAY_TAG);
        entity.addTag(getVisitTag(level, OwnEncounters.getOwner(entity)));
    }

    private static String getVisitTag(Level level, @Nullable UUID owner) {
        String visit = VISIT_TAG + VISIT_COUNTS.getOrDefault(level.dimension(), 0);
        if (owner == null) return visit;
        return visit + "." + PLAYER_VISIT_COUNTS.getOrDefault(new PlayerVisit(level.dimension(), owner), 0);
    }

    static void startNewVisit(Level level, UUID owner) {
        PLAYER_VISIT_COUNTS.merge(new PlayerVisit(level.dimension(), owner), 1, Integer::sum);
        for (PokemonEntity pokemon : OwnEncounters.getLoadedPokemon()) {
            if (pokemon.level() == level && owner.equals(OwnEncounters.getOwner(pokemon)) && isStale(pokemon)) pokemon.discard();
        }
    }

    private static void onLeave(ServerLevel level, ServerPlayer leaving) {
        if (!UltraDimensions.isUltra(level)) return;
        startNewVisit(level, leaving.getUUID());
        if (level.players().stream().allMatch(player -> player == leaving)) onEmptied(level);
    }

    private static void onEmptied(ServerLevel level) {
        VISIT_COUNTS.merge(level.dimension(), 1, Integer::sum);
        PLAYER_VISIT_COUNTS.keySet().removeIf(visit -> visit.world() == level.dimension());
        OCCUPIED_WORLDS.remove(level.dimension());
        level.getEntities(EntityTypeTest.forClass(PokemonEntity.class), UltraStays::isStale).forEach(Entity::discard);
    }

    private static boolean isStale(PokemonEntity pokemon) {
        if (!pokemon.getTags().contains(STAY_TAG) || pokemon.getOwnerUUID() != null || pokemon.isBattling()) return false;
        return !pokemon.getTags().contains(getVisitTag(pokemon.level(), OwnEncounters.getOwner(pokemon)));
    }

    private static void tick(MinecraftServer server) {
        if (server.getTickCount() % CHECK_EVERY != 0) return;
        removeStalePokemon();
        checkForEmptiedWorlds(server);
    }

    private static void removeStalePokemon() {
        for (PokemonEntity pokemon : OwnEncounters.getLoadedPokemon()) {
            Level level = pokemon.level();
            if (!UltraDimensions.isUltra(level)) continue;
            UUID owner = OwnEncounters.getOwner(pokemon);
            if (level.getPlayerByUUID(owner) == null && !pokemon.isBattling()) startNewVisit(level, owner);
            if (!pokemon.isRemoved() && isStale(pokemon)) pokemon.discard();
        }
    }

    private static void checkForEmptiedWorlds(MinecraftServer server) {
        for (ServerLevel level : server.getAllLevels()) {
            if (!UltraDimensions.isUltra(level)) continue;
            if (!level.players().isEmpty()) OCCUPIED_WORLDS.add(level.dimension());
            else if (OCCUPIED_WORLDS.contains(level.dimension())) onEmptied(level);
        }
    }
}
