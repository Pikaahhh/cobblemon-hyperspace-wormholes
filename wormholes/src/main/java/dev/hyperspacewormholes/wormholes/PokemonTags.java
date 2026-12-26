package dev.hyperspacewormholes.wormholes;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

import java.io.IOException;
import java.io.Reader;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Loads Pokemon tags from the tags/pokemon folder in datapacks. */
public final class PokemonTags implements SimpleSynchronousResourceReloadListener {
    private static final String DIRECTORY = "tags/pokemon";
    private static Map<ResourceLocation, List<PokemonEntry>> tags = Map.of();

    public static void register() {
        ResourceManagerHelper.get(PackType.SERVER_DATA).registerReloadListener(new PokemonTags());
    }

    public static List<PokemonEntry> get(ResourceLocation tag) {
        return tags.getOrDefault(tag, List.of());
    }

    @Override
    public ResourceLocation getFabricId() {
        return Wormholes.id("pokemon_tags");
    }

    @Override
    public void onResourceManagerReload(ResourceManager manager) {
        Map<ResourceLocation, List<PokemonEntry>> loaded = new HashMap<>();
        manager.listResourceStacks(DIRECTORY, path -> path.getPath().endsWith(".json")).forEach((file, stack) -> {
            String path = file.getPath();
            ResourceLocation tag = ResourceLocation.fromNamespaceAndPath(file.getNamespace(),
                    path.substring(DIRECTORY.length() + 1, path.length() - ".json".length()));
            Map<String, PokemonEntry> values = new LinkedHashMap<>();
            for (Resource resource : stack) {
                try (Reader reader = resource.openAsReader()) {
                    JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
                    if (json.has("replace") && json.get("replace").getAsBoolean()) values.clear();
                    PokemonEntry.readAll(json.getAsJsonArray("values"), values, file.toString());
                } catch (IOException | RuntimeException e) {
                    Wormholes.LOGGER.error("Couldn't read Pokémon tag {} from {}", tag, resource.sourcePackId(), e);
                }
            }
            loaded.put(tag, PokemonEntry.weighted(values));
        });
        tags = loaded;
    }
}
