package dev.hyperspacewormholes.hyperspace;

import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.biome.Biome;

public class BiomeTypes {
    // Only the first match counts. A dark forest is also a forest, so the odd ones have to go above the common ones
    static List<String> get(Holder<Biome> biome) {
        String path = biome.unwrapKey().map(key -> key.location().getPath()).orElse("");
        if (biome.is(BiomeTags.IS_NETHER)) return List.of("fire", "dark");
        if (biome.is(BiomeTags.IS_END)) return List.of("dragon", "psychic");
        if (containsAny(path, "deep_dark")) return List.of("ghost", "dark");
        if (containsAny(path, "swamp", "bog", "marsh")) return List.of("poison", "water");
        if (biome.is(BiomeTags.IS_OCEAN) || biome.is(BiomeTags.IS_DEEP_OCEAN)) return List.of("water");
        if (biome.is(BiomeTags.IS_RIVER)) return List.of("water", "normal");
        if (biome.is(BiomeTags.IS_BEACH)) return List.of("water", "ground");
        if (containsAny(path, "mushroom")) return List.of("psychic", "fairy");
        if (containsAny(path, "cherry", "flower", "meadow", "lavender")) return List.of("fairy", "grass");
        if (containsAny(path, "dark_forest", "dead", "spooky")) return List.of("ghost", "dark");
        if (biome.is(BiomeTags.IS_JUNGLE)) return List.of("bug", "grass");
        if (containsAny(path, "desert", "dune")) return List.of("ground", "fire");
        if (biome.is(BiomeTags.IS_BADLANDS)) return List.of("ground", "rock");
        if (containsAny(path, "ice", "frozen", "snow", "tundra")) return List.of("ice");
        if (containsAny(path, "windswept")) return List.of("flying", "fighting");
        if (containsAny(path, "stony", "crag")) return List.of("rock", "steel");
        if (containsAny(path, "peak", "slope")) return List.of("dragon", "flying");
        if (biome.is(BiomeTags.IS_SAVANNA)) return List.of("normal", "fire");
        if (containsAny(path, "cave")) return List.of("rock", "steel");
        if (biome.is(BiomeTags.IS_FOREST) || biome.is(BiomeTags.IS_TAIGA)) return List.of("grass", "bug");
        if (containsAny(path, "plains")) return List.of("normal", "electric");
        return List.of("normal", "grass");
    }

    static boolean containsAny(String path, String... words) {
        for (String word : words) {
            if (path.contains(word)) return true;
        }
        return false;
    }
}
