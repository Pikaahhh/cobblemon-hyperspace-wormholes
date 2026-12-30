package dev.hyperspacewormholes.wormholes;

import com.google.gson.*;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import net.fabricmc.loader.api.FabricLoader;

public final class WormholeConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static WormholeConfig instance = new WormholeConfig();

    public boolean requireMount = true;
    public List<String> allowedMounts = List.of("cobblemon:solgaleo", "cobblemon:lunala", "cobblemon:necrozma");
    public boolean gameWormholeColours = true;

    public static WormholeConfig get() {
        return instance;
    }

    public static void load() {
        instance = read(".json", instance);
    }

    @SuppressWarnings("unchecked")
    public static <T> T read(String suffix, T defaults) {
        Path path = FabricLoader.getInstance().getConfigDir().resolve(Wormholes.MOD_ID + suffix);
        T config = defaults;
        try {
            if (Files.exists(path)) {
                config = Objects.requireNonNullElse(GSON.fromJson(Files.readString(path), (Class<T>) defaults.getClass()), defaults);
            }
            Files.writeString(path, GSON.toJson(config));
        } catch (IOException | RuntimeException e) {
            Wormholes.LOGGER.error("Failed to read {}, using defaults", path, e);
        }
        return config;
    }
}
