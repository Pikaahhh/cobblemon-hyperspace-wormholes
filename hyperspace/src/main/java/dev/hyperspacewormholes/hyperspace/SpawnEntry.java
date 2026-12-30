package dev.hyperspacewormholes.hyperspace;

import com.cobblemon.mod.common.api.pokemon.PokemonProperties;
import com.cobblemon.mod.common.api.types.ElementalType;
import com.cobblemon.mod.common.pokemon.*;
import dev.hyperspacewormholes.wormholes.*;
import java.util.*;
import java.util.function.Function;
import net.minecraft.util.RandomSource;
import org.jetbrains.annotations.Nullable;

public record SpawnEntry(Species species, String words, FormData form, PokemonEntry pokemonEntry) {
    static List<SpawnEntry> readTag(String tag) {
        return PokemonTags.get(Hyperspace.id(tag)).stream().filter(entry -> entry.validate(tag + ".json", true)).map(SpawnEntry::of)
                .filter(entry -> entry.species.getImplemented()).toList();
    }

    private static @Nullable SpawnEntry of(PokemonEntry entry) {
        Species species = entry.getSpecies();
        if (species == null) return null;
        return new SpawnEntry(species, entry.getOptions(), entry.findForm(species), entry);
    }

    static SpawnEntry of(String name) {
        return of(PokemonEntry.of(name));
    }

    private String getId() {
        return species.getResourceIdentifier().toString();
    }

    public String getName() {
        return (getId().replaceFirst("^cobblemon:", "") + " " + words).trim();
    }

    public String getProperties() {
        return ("species=" + getId() + " " + words).trim();
    }

    String withAspects() {
        if (form == null) return getId();
        return (getId() + " " + String.join(" ", form.getAspects())).trim();
    }

    public Iterable<ElementalType> getTypes() {
        return form == null ? species.getTypes() : form.getTypes();
    }

    public ElementalType getPrimaryType() {
        return form == null ? species.getPrimaryType() : form.getPrimaryType();
    }

    boolean has(Function<PokemonProperties, ?> property) {
        return property.apply(pokemonEntry.parseProperties()) != null;
    }

    int getBst() {
        Map<?, Integer> stats = form == null ? species.getBaseStats() : form.getBaseStats();
        return stats.values().stream().mapToInt(Integer::intValue).sum();
    }

    public Pokemon create(int level, RandomSource random) {
        int entryLevel = pokemonEntry.pickLevel(level, random);
        if (words.isEmpty()) return species.create(entryLevel);
        PokemonProperties properties = PokemonProperties.Companion.parse(getProperties());
        properties.setLevel(entryLevel);
        return properties.create();
    }

    boolean hasType(List<String> wanted) {
        return hasType(getTypes(), wanted);
    }

    static boolean hasType(Iterable<ElementalType> pokemonTypes, List<String> types) {
        for (ElementalType type : pokemonTypes) {
            if (types.contains(type.getName().toLowerCase(Locale.ROOT))) return true;
        }
        return false;
    }

    static SpawnEntry pickWeighted(List<SpawnEntry> pool, RandomSource random) {
        double first = pool.getFirst().pokemonEntry.weight();
        if (pool.stream().allMatch(entry -> entry.pokemonEntry.weight() == first)) return pool.get(random.nextInt(pool.size()));
        double roll = random.nextDouble() * pool.stream().mapToDouble(entry -> entry.pokemonEntry.weight()).sum();
        for (SpawnEntry entry : pool) {
            roll -= entry.pokemonEntry.weight();
            if (roll < 0) return entry;
        }
        return pool.getLast();
    }
}
