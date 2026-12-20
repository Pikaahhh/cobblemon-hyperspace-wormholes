package dev.hyperspacewormholes.wormholes;

import com.cobblemon.mod.common.api.Priority;
import com.cobblemon.mod.common.api.events.CobblemonEvents;
import dev.hyperspacewormholes.wormholes.ride.WormholePokemon;
import kotlin.Unit;

/** Keeps Ultra Beasts out of natural spawns; they only come through wormholes and the Item Analyser. */
public final class UltraBeastSpawns {
    private UltraBeastSpawns() {}

    public static void register() {
        CobblemonEvents.POKEMON_ENTITY_SPAWN.subscribe(Priority.HIGHEST, event -> {
            if (WormholePokemon.isUltraBeast(event.getEntity().getPokemon().getSpecies())) event.cancel();
            return Unit.INSTANCE;
        });
    }
}
