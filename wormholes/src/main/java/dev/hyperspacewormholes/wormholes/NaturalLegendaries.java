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

/**
 * Stops wild legendaries from other mods' spawn files (AllTheMons x Mega Showdown adds most of them). Only Cobblemon's
 * spawners fire SpawnEvent, so fossils, items, commands, eggs and H&W's own encounters aren't affected.
 * Hoopa, Cosmog and Necrozma never spawn from a file, as H&W has its own events for them. While the
 * disableNaturalLegendaries gamerule is on (the default), nothing labelled legendary or mythical spawns around players or
 * from fishing either, except the Zygarde Cores that the Zygarde Cube picks up.
 */
public final class NaturalLegendaries {
    private static final Set<String> ONLY_THROUGH_HW = Set.of("hoopa", "cosmog", "necrozma");
    private static final Set<String> LEGENDARY = Set.of("legendary", "mythical");
    /** The aspect Mega Showdown's Zygarde Cube recognises a Zygarde Core by. */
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
        PokemonEntity entity = event.getEntity();
        Species species = entity.getPokemon().getSpecies();
        if (ONLY_THROUGH_HW.contains(species.getResourceIdentifier().getPath())
                || wild(event) && species.getLabels().stream().anyMatch(LEGENDARY::contains)
                && !entity.getPokemon().getAspects().contains(ZYGARDE_CORE) && disabled(entity.level().getServer())) {
            event.cancel();
            Wormholes.LOGGER.debug("Stopped a natural {} spawn", species.getName());
        }
    }

    /** Whether it came from the spawner around a player (/spawnpokemonfrompool uses it too) or from fishing. */
    private static boolean wild(SpawnEvent<PokemonEntity> event) {
        return event.getSpawner() instanceof PlayerSpawner || event.getCause() instanceof FishingSpawnCause;
    }

    private static boolean disabled(@Nullable MinecraftServer server) {
        return server != null && server.getGameRules().getBoolean(Wormholes.DISABLE_NATURAL_LEGENDARIES);
    }
}
