package dev.hyperspacewormholes.hyperspace;

import com.cobblemon.mod.common.api.pokemon.PokemonSpecies;
import com.cobblemon.mod.common.pokemon.Species;
import com.cobblemon.mod.common.pokemon.ai.MoveBehaviour;
import dev.hyperspacewormholes.wormholes.GameplayConfig;
import java.util.*;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import org.jetbrains.annotations.Nullable;

public class LegendaryPool {
    private static final Set<String> NEVER_SPAWNED = Set.of("cosmog", "cosmoem", "solgaleo", "lunala");
    private static final Set<String> MONUMENT_LEGENDS = Set.of(
            "articuno", "zapdos", "moltres", "mew", "celebi", "entei", "raikou", "suicune", "lugia", "hooh", "latias", "latios",
            "regirock", "regice", "registeel", "uxie", "mesprit", "azelf", "dialga", "palkia", "giratina", "heatran", "regigigas",
            "cresselia", "darkrai", "victini", "cobalion", "terrakion", "virizion", "reshiram", "zekrom", "kyurem", "keldeo",
            "meloetta", "enamorus", "hoopa", "xerneas", "yveltal", "cosmog", "marshadow", "zacian", "zamazenta", "eternatus",
            "regieleki", "regidrago", "glastrier", "spectrier", "calyrex", "wochien", "chienpao", "tinglu", "chiyu");
    private static final Set<String> PARADOX_LEGENDS = Set.of("walkingwake", "ironleaves", "gougingfire", "ragingbolt",
            "ironboulder", "ironcrown");

    private static List<SpawnEntry> entries = List.of();

    static void load() {
        entries = SpawnEntry.readTag("legendaries");
    }

    public static boolean isLegendary(Species species) {
        Set<String> labels = species.getLabels();
        return PARADOX_LEGENDS.contains(species.getResourceIdentifier().getPath())
                || labels.contains("legendary") && !labels.contains("ultra_beast") && !labels.contains("paradox");
    }

    public static boolean canBeBoss(Species species) {
        return entries.stream().anyMatch(legend -> legend.species().equals(species))
                || species.getLabels().contains("legendary") || species.getLabels().contains("mythical");
    }

    public static List<SpawnEntry> getAll() {
        boolean monuments = GameplayConfig.get().isMonumentsOnly() && FabricLoader.getInstance().isModLoaded("legendarymonuments");
        List<SpawnEntry> pool = new ArrayList<>();
        for (Species species : PokemonSpecies.getImplemented()) {
            String path = species.getResourceIdentifier().getPath();
            MoveBehaviour movement = species.getBehaviour().getMoving();
            if (NEVER_SPAWNED.contains(path) || monuments && MONUMENT_LEGENDS.contains(path)) continue;
            if (!movement.getWalk().getCanWalk() && !movement.getFly().getCanFly()) continue;
            for (SpawnEntry legend : entries) {
                if (legend.species().equals(species)) pool.add(legend);
            }
        }
        return pool;
    }

    public static @Nullable SpawnEntry pick(List<String> types, ServerPlayer player, RandomSource random) {
        List<SpawnEntry> any = getAll().stream().filter(legend -> legend.pokemonEntry().isAllowedFor(player)).toList();
        if (any.isEmpty()) return null;
        List<SpawnEntry> ofType = any.stream().filter(legend -> legend.hasType(types)).toList();
        return SpawnEntry.pickWeighted(ofType.isEmpty() ? any : ofType, random);
    }

    static @Nullable SpawnEntry find(String name) {
        for (SpawnEntry legend : entries) {
            if (legend.getName().equals(name)) return legend;
        }
        SpawnEntry named = SpawnEntry.of(name);
        if (named == null || !named.words().isEmpty()) return named;
        return entries.stream().filter(legend -> legend.species().equals(named.species()) && legend.form() == null)
                .findFirst().orElse(named);
    }
}
