package dev.hyperspacewormholes.wormholes;

import com.google.gson.*;
import java.io.*;
import java.util.*;
import net.fabricmc.fabric.api.resource.*;
import net.minecraft.resources.*;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.*;

public final class PokemonTags implements SimpleSynchronousResourceReloadListener {
    private static final FileToIdConverter FILES = FileToIdConverter.json("tags/pokemon");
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
        FILES.listMatchingResourceStacks(manager).forEach((file, stack) -> {
            Map<String, PokemonEntry> values = new LinkedHashMap<>();
            for (Resource resource : stack) {
                try (Reader reader = resource.openAsReader()) {
                    JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
                    if (json.has("replace") && json.get("replace").getAsBoolean()) values.clear();
                    PokemonEntry.readAll(json.getAsJsonArray("values"), values, file.toString());
                } catch (IOException | RuntimeException e) {
                    Wormholes.LOGGER.error("Couldn't read Pokémon tag {} from {}", FILES.fileToId(file), resource.sourcePackId(), e);
                }
            }
            loaded.put(FILES.fileToId(file), PokemonEntry.filterUsable(values));
        });
        tags = loaded;
    }
}
