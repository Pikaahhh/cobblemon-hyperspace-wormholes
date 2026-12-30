package dev.hyperspacewormholes.wormholes;

import com.cobblemon.mod.common.api.Priority;
import com.cobblemon.mod.common.api.events.CobblemonEvents;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.cobblemon.mod.common.pokemon.Species;
import dev.hyperspacewormholes.wormholes.ride.*;
import kotlin.Unit;

public final class UltraBeastSpawns {
    public static void register() {
        CobblemonEvents.POKEMON_ENTITY_SPAWN.subscribe(Priority.HIGHEST, event -> {
            PokemonEntity entity = event.getEntity();
            Species species = entity.getPokemon().getSpecies();
            boolean canSpawn = species.getImplemented() && CustomWormholes.isCustomWorld(entity.level());
            if (WormholePokemon.isUltraBeast(species) && !canSpawn) event.cancel();
            return Unit.INSTANCE;
        });
    }
}
