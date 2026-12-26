package dev.hyperspacewormholes.wormholes.ride;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import dev.hyperspacewormholes.wormholes.Wormholes;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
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
        Wormholes.onEntityLoad(UltraStays::onLoad);
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> sweep(event.getServer()));
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> {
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
