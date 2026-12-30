package dev.hyperspacewormholes.usum.client;

import com.google.gson.*;
import dev.hyperspacewormholes.usum.*;
import dev.hyperspacewormholes.wormholes.Wormholes;
import dev.hyperspacewormholes.wormholes.client.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.*;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;

public final class MoveFxClient implements ClientModInitializer {
    private record Shake(double start, CameraShakePayload payload) {}

    private static final float SHAKE_DEGREES = 0.035f;
    private static final double FULL_SHAKE_RANGE = 24;
    private static final double MAX_SHAKE_RANGE = 48;
    private static final long SEED = 0x9E3779B97F4A7C15L;
    private static final long YAW_SEED = 11 * 31 + SEED, PITCH_SEED = 23 * 31 + SEED;
    private static final List<Shake> shakes = new ArrayList<>();
    private static boolean cameraShake = true;

    @Override
    public void onInitializeClient() {
        loadConfig();
        ClientPlayNetworking.registerGlobalReceiver(CameraShakePayload.TYPE, (payload, context) -> {
            if (cameraShake) shakes.add(new Shake(getTime(0) + payload.delay() * 20, payload));
        });
        ClientPlayNetworking.registerGlobalReceiver(ModelMotionPayload.TYPE, (payload, context) -> ModelMotion.add(payload));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.level == null) clear();
            shakes.removeIf(shake -> (getTime(0) - shake.start) / 20.0 > shake.payload.duration());
            ModelMotion.tick(getTime(0));
        });
        WormholesClient.onDisconnect(MoveFxClient::clear);
    }

    private static void clear() {
        shakes.clear();
        ModelMotion.clear();
    }

    static double getTime(float partialTick) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return -1;
        return level.getGameTime() + (double) partialTick;
    }

    public static @Nullable float[] getShake(float partialTick) {
        double now = getTime(partialTick);
        StrongestShake strongest = new StrongestShake();
        for (Shake shake : shakes) {
            CameraShakePayload payload = shake.payload;
            double seconds = (now - shake.start) / 20.0;
            double distance = Minecraft.getInstance().player.getEyePosition(partialTick).distanceTo(payload.centre());
            if (seconds < 0 || seconds > payload.duration() || distance > MAX_SHAKE_RANGE) continue;
            double closeness = 1;
            if (distance >= FULL_SHAKE_RANGE) {
                closeness = (MAX_SHAKE_RANGE - distance) / (MAX_SHAKE_RANGE - FULL_SHAKE_RANGE);
            }
            double strength = Mth.lerp(seconds / payload.duration(), payload.from(), payload.to()) * closeness;
            strongest.add((float) strength, payload.rate(), YAW_SEED, PITCH_SEED);
        }
        return strongest.getTurn(now, SHAKE_DEGREES);
    }

    private static void loadConfig() {
        Path file = FabricLoader.getInstance().getConfigDir().resolve(MoveFx.NAMESPACE + ".json");
        JsonObject json = new JsonObject();
        try (Reader reader = Files.newBufferedReader(file)) {
            json = JsonParser.parseReader(reader).getAsJsonObject();
            if (json.has("cameraShake")) {
                cameraShake = json.get("cameraShake").getAsBoolean();
                return;
            }
        } catch (NoSuchFileException ignored) {
            // There's none yet and it gets written below
        } catch (IOException | RuntimeException e) {
            // Writing the defaults now would delete everything the player typed into it
            Wormholes.LOGGER.warn("[movefx] can't read {}, using the defaults: {}", file, e.toString());
            return;
        }

        json.addProperty("cameraShake", true);
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, new GsonBuilder().setPrettyPrinting().create().toJson(json) + "\n");
        } catch (IOException e) {
            Wormholes.LOGGER.warn("[movefx] can't write {}: {}", file, e.toString());
        }
    }
}
