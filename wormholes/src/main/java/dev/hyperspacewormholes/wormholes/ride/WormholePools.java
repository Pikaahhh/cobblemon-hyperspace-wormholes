package dev.hyperspacewormholes.wormholes.ride;

import com.google.gson.*;
import dev.hyperspacewormholes.wormholes.*;
import java.io.*;
import java.util.*;
import net.fabricmc.fabric.api.resource.*;
import net.minecraft.resources.*;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.*;
import net.minecraft.world.level.Level;

public final class WormholePools implements SimpleSynchronousResourceReloadListener {
    private static final FileToIdConverter FILES = FileToIdConverter.json("wormhole_pools");
    private static Map<String, Pool> pools = Map.of();

    public record Pool(List<PokemonEntry> pokemon, List<PokemonEntry> legendaries) {}

    public static void register() {
        ResourceManagerHelper.get(PackType.SERVER_DATA).registerReloadListener(new WormholePools());
    }

    public static List<Pool> getWilds() {
        return WormholeType.WILDS_COLOURS.stream().map(WormholePools::getPool).toList();
    }

    public static Pool getPool(ResourceKey<Level> wildsWorld) {
        return getPool(WormholeType.ofWilds(wildsWorld));
    }

    private static Pool getPool(WormholeType colour) {
        return pools.getOrDefault(colour.colourName(), new Pool(List.of(), List.of()));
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
        FILES.listMatchingResourceStacks(manager).forEach((file, stack) -> {
            if (file.getNamespace().equals(Wormholes.MOD_ID)) loaded.put(FILES.fileToId(file).getPath(), readPool(file, stack));
        });
        pools = loaded;
        warnAboutOldTags();
    }

    private static Pool readPool(ResourceLocation file, List<Resource> stack) {
        Map<String, PokemonEntry> pokemon = new LinkedHashMap<>();
        Map<String, PokemonEntry> legendaries = new LinkedHashMap<>();
        for (Resource resource : stack) {
            try (Reader reader = resource.openAsReader()) {
                JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
                if (json.has("replace") && json.get("replace").getAsBoolean()) {
                    pokemon.clear();
                    legendaries.clear();
                }
                if (json.has("pokemon")) PokemonEntry.readAll(json.getAsJsonArray("pokemon"), pokemon, file.toString());
                if (json.has("legendaries")) PokemonEntry.readAll(json.getAsJsonArray("legendaries"), legendaries, file.toString());
            } catch (IOException | RuntimeException e) {
                Wormholes.LOGGER.error("Couldn't read wormhole pool {} from {}", file, resource.sourcePackId(), e);
            }
        }
        return new Pool(PokemonEntry.filterUsable(pokemon), PokemonEntry.filterUsable(legendaries));
    }

    private static void warnAboutOldTags() {
        for (String tag : List.of("wilds_cliff", "wilds_crag", "wilds_cave", "wilds_water")) {
            List<PokemonEntry> legendaries = PokemonTags.get(Wormholes.id(tag + "_legendaries"));
            if (PokemonTags.get(Wormholes.id(tag)).isEmpty() && legendaries.isEmpty()) continue;
            Wormholes.LOGGER.warn("The Pokémon tag {}:{} isn't used since 2.1.0; the Wilds Pokémon are in"
                    + " data/{}/wormhole_pools/<colour>.json", Wormholes.MOD_ID, tag, Wormholes.MOD_ID);
        }
    }

    static void validate() {
        pools.forEach((colour, pool) -> {
            validate(colour, pool.pokemon());
            validate(colour, pool.legendaries());
        });
        for (int i = 1; i <= 3; i++) validate("wormhole_lv" + i, PokemonTags.get(Wormholes.id("wormhole_lv" + i)));
    }

    private static void validate(String file, List<PokemonEntry> entries) {
        for (PokemonEntry entry : entries) entry.validate(file + ".json", true);
    }
}
