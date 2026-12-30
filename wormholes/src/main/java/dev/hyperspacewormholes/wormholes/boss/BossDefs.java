package dev.hyperspacewormholes.wormholes.boss;

import com.google.gson.*;
import dev.hyperspacewormholes.wormholes.Wormholes;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.stream.Stream;
import net.minecraft.resources.*;
import net.minecraft.server.MinecraftServer;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.server.*;
import org.jetbrains.annotations.Nullable;

public final class BossDefs {
    private static final FileToIdConverter FILES = FileToIdConverter.json("bosses");
    private static final Map<ResourceLocation, BossDef> BOSSES = new LinkedHashMap<>();

    public static void register() {
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent event) -> reload(event.getServer()));
        NeoForge.EVENT_BUS.addListener((OnDatapackSyncEvent event) -> {
            // A player means they just joined, without one it's /reload
            if (event.getPlayer() == null) reload(event.getPlayerList().getServer());
        });
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> BOSSES.clear());
    }

    public static @Nullable BossDef get(ResourceLocation id) {
        return BOSSES.get(id);
    }

    public static @Nullable BossDef find(String name) {
        return BOSSES.get(parseId(name));
    }

    public static List<ResourceLocation> getIds() {
        return List.copyOf(BOSSES.keySet());
    }

    private static @Nullable ResourceLocation parseId(String name) {
        return ResourceLocation.tryParse(name.contains(":") ? name : Wormholes.MOD_ID + ":" + name);
    }

    public static int reload(MinecraftServer server) {
        Map<ResourceLocation, JsonObject> definitions = new LinkedHashMap<>();
        Wormholes.readFiles(server.getResourceManager(), FILES, "[boss] couldn't read boss data {}", definitions::put);
        Path folder = FMLPaths.CONFIGDIR.get().resolve(Wormholes.MOD_ID).resolve("bosses");
        try {
            Files.createDirectories(folder);
            try (Stream<Path> files = Files.list(folder)) {
                files.filter(file -> file.toString().endsWith(".json")).sorted().forEach(file -> addOverride(file, definitions));
            }
        } catch (IOException e) {
            Wormholes.LOGGER.error("[boss] couldn't read the boss override folder {}", folder, e);
        }
        BOSSES.clear();
        definitions.forEach((id, json) -> {
            try {
                BOSSES.put(id, new BossDef(id, json));
            } catch (RuntimeException e) {
                Wormholes.LOGGER.error("[boss] boss data {} is invalid", id, e);
            }
        });
        Wormholes.LOGGER.info("[boss] loaded {} boss definitions: {}", BOSSES.size(), BOSSES.keySet());
        return BOSSES.size();
    }

    // namespace__boss.json, or just boss.json for ours
    private static void addOverride(Path file, Map<ResourceLocation, JsonObject> definitions) {
        String name = file.getFileName().toString().replaceFirst("\\.json$", "");
        int split = name.indexOf("__");
        ResourceLocation id = parseId(split > 0 ? name.substring(0, split) + ":" + name.substring(split + 2) : name);
        if (id == null) {
            Wormholes.LOGGER.warn("[boss] skipping override {}: not a valid id", file);
            return;
        }
        try {
            JsonObject override = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
            definitions.computeIfAbsent(id, key -> new JsonObject()).asMap().putAll(override.asMap());
        } catch (IOException | RuntimeException e) {
            Wormholes.LOGGER.error("[boss] couldn't read boss override {}", file, e);
        }
    }
}
