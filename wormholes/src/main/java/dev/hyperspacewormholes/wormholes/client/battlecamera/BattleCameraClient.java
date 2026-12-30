package dev.hyperspacewormholes.wormholes.client.battlecamera;

import com.google.gson.*;
import dev.hyperspacewormholes.wormholes.Wormholes;
import dev.hyperspacewormholes.wormholes.client.WormholesClient;
import java.io.*;
import java.nio.file.*;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.loading.FMLPaths;

public final class BattleCameraClient {
    private static boolean enabled = true;

    public static void init(IEventBus modBus) {
        loadConfig();
        WormholesClient.onTick(BattleCamera::tick);
    }

    public static boolean isEnabled() { return enabled; }

    private static void loadConfig() {
        Path file = FMLPaths.CONFIGDIR.get().resolve("horizons_movefx_camera.json");
        JsonObject json = new JsonObject();
        try (Reader reader = Files.newBufferedReader(file)) {
            json = JsonParser.parseReader(reader).getAsJsonObject();
            if (json.has("battleCamera")) {
                enabled = json.get("battleCamera").getAsBoolean();
                return;
            }
        } catch (NoSuchFileException ignored) {
            // Gets written below
        } catch (IOException | RuntimeException e) {
            Wormholes.LOGGER.warn("Can't read {}, using the default: {}", file, e.toString());
            return;
        }
        json.addProperty("battleCamera", true);
        try {
            Files.writeString(file, new GsonBuilder().setPrettyPrinting().create().toJson(json) + "\n");
        } catch (IOException ignored) {
        }
    }
}
