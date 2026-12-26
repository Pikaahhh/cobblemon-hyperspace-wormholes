package dev.hyperspacewormholes.wormholes.ride;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.hyperspacewormholes.wormholes.PokemonEntry;
import dev.hyperspacewormholes.wormholes.PokemonTags;
import dev.hyperspacewormholes.wormholes.Wormholes;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.level.Level;

import java.io.IOException;
import java.io.Reader;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Loads the Pokemon past each Wilds wormhole from the wormhole_pools files. */
public final class WormholePools implements SimpleSynchronousResourceReloadListener {
    private static final String DIRECTORY = "wormhole_pools";
    private static final List<String> OLD_TAGS = List.of("wilds_cliff", "wilds_crag", "wilds_cave", "wilds_water");
    private static Map<String, Pool> pools = Map.of();

    public record Pool(List<PokemonEntry> pokemon, List<PokemonEntry> legendaries) {
        static final Pool EMPTY = new Pool(List.of(), List.of());
    }

    public static void register() {
        ResourceManagerHelper.get(PackType.SERVER_DATA).registerReloadListener(new WormholePools());
    }

    public static String colourName(WormholeType type) {
        return switch (type) {
            case RED -> "red";
            case GREEN -> "green";
            case YELLOW -> "yellow";
            case WATER -> "blue";
            default -> type.name().toLowerCase(Locale.ROOT);
        };
    }

    public static List<Pool> wilds() {
        return List.of(WormholeType.RED, WormholeType.GREEN, WormholeType.YELLOW, WormholeType.WATER).stream()
                .map(type -> pools.getOrDefault(colourName(type), Pool.EMPTY)).toList();
    }

    public static Pool of(ResourceKey<Level> wildsWorld) {
        return pools.getOrDefault(colourName(WormholeType.ofWilds(wildsWorld)), Pool.EMPTY);
    }

    @Override
    public ResourceLocation getFabricId() {
        return Wormholes.id("wormhole_pools");
    }

    @Override
    public Collection<ResourceLocation> getFabricDependencies() {
        return List.of(Wormholes.id("pokemon_tags"));
    }

    @Override
    public void onResourceManagerReload(ResourceManager manager) {
        Map<String, Pool> loaded = new HashMap<>();
        manager.listResourceStacks(DIRECTORY, path -> path.getPath().endsWith(".json")).forEach((file, stack) -> {
            if (!file.getNamespace().equals(Wormholes.MOD_ID)) return;
            String path = file.getPath();
            String colour = path.substring(DIRECTORY.length() + 1, path.length() - ".json".length());
            Map<String, PokemonEntry> pokemon = new LinkedHashMap<>(), legendaries = new LinkedHashMap<>();
            for (Resource resource : stack) {
                try (Reader reader = resource.openAsReader()) {
                    JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
                    if (json.has("replace") && json.get("replace").getAsBoolean()) {
                        pokemon.clear();
                        legendaries.clear();
                    }
                    if (json.has("pokemon")) PokemonEntry.readAll(json.getAsJsonArray("pokemon"), pokemon, file.toString());
                    if (json.has("legendaries")) {
                        PokemonEntry.readAll(json.getAsJsonArray("legendaries"), legendaries, file.toString());
                    }
                } catch (IOException | RuntimeException e) {
                    Wormholes.LOGGER.error("Couldn't read wormhole pool {} from {}", file, resource.sourcePackId(), e);
                }
            }
            loaded.put(colour, new Pool(PokemonEntry.weighted(pokemon), PokemonEntry.weighted(legendaries)));
        });
        pools = loaded;
        for (String tag : OLD_TAGS) {
            if (!PokemonTags.get(Wormholes.id(tag)).isEmpty() || !PokemonTags.get(Wormholes.id(tag + "_legendaries")).isEmpty()) {
                Wormholes.LOGGER.warn("The Pokémon tag {}:{} isn't used since 2.1.0; the Wilds Pokémon are in data/{}/{}/<colour>.json",
                        Wormholes.MOD_ID, tag, Wormholes.MOD_ID, DIRECTORY);
            }
        }
    }

    static void check() {
        pools.forEach((colour, pool) -> {
            for (PokemonEntry entry : pool.pokemon()) entry.check(colour + ".json", true);
            for (PokemonEntry entry : pool.legendaries()) entry.check(colour + ".json", true);
        });
        for (int i = 1; i <= 3; i++) {
            String tag = "wormhole_lv" + i;
            for (PokemonEntry entry : PokemonTags.get(Wormholes.id(tag))) entry.check(tag + ".json", true);
        }
    }
}
