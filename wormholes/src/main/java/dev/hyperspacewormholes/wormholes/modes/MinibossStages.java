package dev.hyperspacewormholes.wormholes.modes;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.hyperspacewormholes.wormholes.Wormholes;
import dev.hyperspacewormholes.wormholes.ride.UltraZones;
import dev.hyperspacewormholes.wormholes.world.Zone;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.Reader;
import java.util.HashMap;
import java.util.Map;

/**
 * Where each Ultra Beast world's miniboss battle is staged: data/&lt;namespace&gt;/miniboss_stages/&lt;world&gt;.json,
 * read on server start and /reload. Positions (ultra_beast, pokemon, player, camera, look) are blocks from the zone's
 * Ultra Beast spot (Zone.spot), plus the camera's fov. Progression checks them against the world before using them.
 */
public final class MinibossStages {
    private static final String FOLDER = "miniboss_stages";
    private static final Map<ResourceLocation, Stage> STAGES = new HashMap<>();

    public record Stage(@Nullable Vec3 ultraBeast, Vec3 pokemon, Vec3 player, Vec3 camera, Vec3 look, float fov) {
        Stage at(Vec3 origin) {
            return new Stage(ultraBeast == null ? null : ultraBeast.add(origin), pokemon.add(origin), player.add(origin),
                    camera.add(origin), look.add(origin), fov);
        }
    }

    private MinibossStages() {}

    static void register() {
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent event) -> reload(event.getServer()));
        NeoForge.EVENT_BUS.addListener((OnDatapackSyncEvent event) -> {
            if (event.getPlayer() == null) reload(event.getPlayerList().getServer());
        });
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> STAGES.clear());
    }

    private static void reload(MinecraftServer server) {
        STAGES.clear();
        for (Map.Entry<ResourceLocation, Resource> entry : server.getResourceManager()
                .listResources(FOLDER, file -> file.getPath().endsWith(".json")).entrySet()) {
            ResourceLocation file = entry.getKey();
            String path = file.getPath().substring(FOLDER.length() + 1, file.getPath().length() - ".json".length());
            try (Reader reader = entry.getValue().openAsReader()) {
                JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
                STAGES.put(ResourceLocation.fromNamespaceAndPath(file.getNamespace(), path), new Stage(vec(json, "ultra_beast"),
                        need(json, "pokemon"), need(json, "player"), need(json, "camera"), need(json, "look"),
                        json.has("fov") ? json.get("fov").getAsFloat() : 60f));
            } catch (IOException | RuntimeException e) {
                Wormholes.LOGGER.error("[progression] couldn't read miniboss stage {}", file, e);
            }
        }
        Wormholes.LOGGER.info("[progression] loaded {} miniboss stages: {}", STAGES.size(), STAGES.keySet());
    }

    /** This world's stage, placed at its zone's copy nearest (x, z), or null when it has none. */
    static @Nullable Stage at(ServerLevel level, double x, double z) {
        Stage stage = STAGES.get(level.dimension().location());
        Zone zone = stage == null ? null : UltraZones.of(level);
        if (zone == null) return null;
        BlockPos spot = zone.near(x, z).spot();
        return spot == null ? null : stage.at(Vec3.atLowerCornerOf(spot));
    }

    private static Vec3 need(JsonObject json, String key) {
        Vec3 v = vec(json, key);
        if (v == null) throw new IllegalArgumentException("missing " + key);
        return v;
    }

    private static @Nullable Vec3 vec(JsonObject json, String key) {
        JsonElement e = json.get(key);
        if (e == null || !e.isJsonArray()) return null;
        JsonArray a = e.getAsJsonArray();
        return new Vec3(a.get(0).getAsDouble(), a.get(1).getAsDouble(), a.get(2).getAsDouble());
    }
}
