package dev.hyperspacewormholes.wormholes;

import com.cobblemon.mod.common.api.Priority;
import com.cobblemon.mod.common.api.events.CobblemonEvents;
import com.cobblemon.mod.common.api.events.entity.SpawnEvent;
import com.cobblemon.mod.common.api.spawning.fishing.FishingSpawnCause;
import com.cobblemon.mod.common.api.spawning.spawner.PlayerSpawner;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.cobblemon.mod.common.pokemon.Species;
import kotlin.Unit;
import net.minecraft.server.MinecraftServer;
import org.jetbrains.annotations.Nullable;

import java.util.Set;

/** Stops legendaries from spawning naturally through other mods' spawn files. */
public final class NaturalLegendaries {
    private static final Set<String> ONLY_THROUGH_HW = Set.of("hoopa", "cosmog", "necrozma");
    private static final Set<String> LEGENDARY = Set.of("legendary", "mythical");
    private static final String ZYGARDE_CORE = "core-percent";

    private NaturalLegendaries() {}

    public static void register() {
        CobblemonEvents.POKEMON_ENTITY_SPAWN.subscribe(Priority.HIGHEST, event -> {
            check(event);
            return Unit.INSTANCE;
        });
    }

    private static void check(SpawnEvent<PokemonEntity> event) {
        if (event.isCanceled()) return;
        Species species = event.getEntity().getPokemon().getSpecies();
        if (shouldStop(event, species)) {
            event.cancel();
            Wormholes.LOGGER.debug("Stopped a natural {} spawn", species.getName());
        }
    }

    private static boolean shouldStop(SpawnEvent<PokemonEntity> event, Species species) {
        if (ONLY_THROUGH_HW.contains(species.getResourceIdentifier().getPath())) return true;
        if (!isNatural(event) || species.getLabels().stream().noneMatch(LEGENDARY::contains)) return false;
        PokemonEntity entity = event.getEntity();
        return !entity.getPokemon().getAspects().contains(ZYGARDE_CORE) && legendariesDisabled(entity.level().getServer());
    }

    private static boolean isNatural(SpawnEvent<PokemonEntity> event) {
        return event.getSpawner() instanceof PlayerSpawner || event.getCause() instanceof FishingSpawnCause;
    }

    private static boolean legendariesDisabled(@Nullable MinecraftServer server) {
        return server != null && server.getGameRules().getBoolean(Wormholes.DISABLE_NATURAL_LEGENDARIES);
    }
}
