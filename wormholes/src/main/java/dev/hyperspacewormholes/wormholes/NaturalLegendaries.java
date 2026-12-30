package dev.hyperspacewormholes.wormholes;

import com.cobblemon.mod.common.api.Priority;
import com.cobblemon.mod.common.api.events.CobblemonEvents;
import com.cobblemon.mod.common.api.events.entity.SpawnEvent;
import com.cobblemon.mod.common.api.spawning.fishing.FishingSpawnCause;
import com.cobblemon.mod.common.api.spawning.spawner.PlayerSpawner;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.cobblemon.mod.common.pokemon.Pokemon;
import java.util.Set;
import kotlin.Unit;
import net.minecraft.world.level.GameRules;

public final class NaturalLegendaries {
    private static final Set<String> ONLY_THROUGH_HW = Set.of("hoopa", "cosmog", "necrozma");
    private static final Set<String> LEGENDARY_LABELS = Set.of("legendary", "mythical");

    public static void register() {
        CobblemonEvents.POKEMON_ENTITY_SPAWN.subscribe(Priority.HIGHEST, event -> {
            if (!event.isCanceled() && shouldBlock(event)) event.cancel();
            return Unit.INSTANCE;
        });
    }

    private static boolean shouldBlock(SpawnEvent<PokemonEntity> event) {
        Pokemon pokemon = event.getEntity().getPokemon();
        if (ONLY_THROUGH_HW.contains(pokemon.getSpecies().getResourceIdentifier().getPath())) return true;

        GameRules rules = event.getEntity().level().getGameRules();
        if (!isNatural(event) || !rules.getBoolean(Wormholes.DISABLE_NATURAL_LEGENDARIES)) return false;
        boolean isZygardeCore = pokemon.getAspects().contains("core-percent");
        return !isZygardeCore && pokemon.getSpecies().getLabels().stream().anyMatch(LEGENDARY_LABELS::contains);
    }

    public static boolean isNatural(SpawnEvent<PokemonEntity> event) {
        return event.getSpawner() instanceof PlayerSpawner || event.getCause() instanceof FishingSpawnCause;
    }
}
