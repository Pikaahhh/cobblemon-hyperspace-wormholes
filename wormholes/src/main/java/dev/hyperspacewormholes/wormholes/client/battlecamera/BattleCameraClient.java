package dev.hyperspacewormholes.wormholes.client.battlecamera;

import com.google.gson.*;
import dev.hyperspacewormholes.wormholes.Wormholes;
import java.io.*;
import java.nio.file.*;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;

public final class BattleCameraClient implements ClientModInitializer {
    private static boolean enabled = true;

    @Override
    public void onInitializeClient() {
        loadConfig();
        ClientTickEvents.END_CLIENT_TICK.register(BattleCamera::tick);
    }

    public static boolean isEnabled() { return enabled; }

    private static void loadConfig() {
        Path file = FabricLoader.getInstance().getConfigDir().resolve("horizons_movefx_camera.json");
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
