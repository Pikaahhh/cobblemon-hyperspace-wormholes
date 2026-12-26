package dev.hyperspacewormholes.wormholes.modes;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.hyperspacewormholes.wormholes.Wormholes;
import dev.hyperspacewormholes.wormholes.boss.BossCamera;
import dev.hyperspacewormholes.wormholes.ride.UltraZones;
import dev.hyperspacewormholes.wormholes.world.Zone;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.packs.resources.Resource;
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

/** Where each miniboss battle is staged, from data/&lt;namespace&gt;/miniboss_stages/&lt;world&gt;.json. */
public final class MinibossStages {
    private static final String FOLDER = "miniboss_stages";
    private static final Map<ResourceLocation, Stage> STAGES = new HashMap<>();

    public record Stage(@Nullable Vec3 ultraBeast, Vec3 pokemon, Vec3 player, BossCamera camera) {
        Stage at(Vec3 origin, Vec3 beast) {
            Vec3 moved = ultraBeast == null ? origin.add(0.5, 0, 0.5).subtract(beast) : Vec3.ZERO;
            return new Stage(ultraBeast == null ? null : ultraBeast.add(origin), pokemon.add(origin), player.add(origin),
                    new BossCamera(camera.position().add(moved), camera.look().add(moved), camera.fov(), camera.facing()));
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
                Vec3 beast = vec(json, "ultra_beast");
                BossCamera camera = BossCamera.read(json);
                if (camera == null) camera = oldCamera(json, beast);
                if (camera.look() == null) throw new IllegalArgumentException("camera needs a look");
                STAGES.put(ResourceLocation.fromNamespaceAndPath(file.getNamespace(), path), new Stage(beast,
                        need(json, "pokemon"), need(json, "player"), camera));
            } catch (IOException | RuntimeException e) {
                Wormholes.LOGGER.error("[progression] couldn't read miniboss stage {}", file, e);
            }
        }
        Wormholes.LOGGER.info("[progression] loaded {} miniboss stages: {}", STAGES.size(), STAGES.keySet());
    }

    static @Nullable Stage at(ServerLevel level, Vec3 beast) {
        Stage stage = STAGES.get(level.dimension().location());
        Zone zone = stage == null ? null : UltraZones.of(level);
        if (zone == null) return null;
        BlockPos spot = zone.near(beast.x, beast.z).spot();
        return spot == null ? null : stage.at(Vec3.atLowerCornerOf(spot), beast);
    }

    private static BossCamera oldCamera(JsonObject json, @Nullable Vec3 beast) {
        Vec3 from = beast != null ? beast : new Vec3(0.5, 0, 0.5);
        return new BossCamera(need(json, "camera").subtract(from), need(json, "look").subtract(from),
                json.has("fov") ? json.get("fov").getAsFloat() : 60f, BossCamera.Facing.WORLD);
    }

    private static Vec3 need(JsonObject json, String key) {
        Vec3 value = vec(json, key);
        if (value == null) throw new IllegalArgumentException("missing " + key);
        return value;
    }

    private static @Nullable Vec3 vec(JsonObject json, String key) {
        JsonElement element = json.get(key);
        if (element == null || !element.isJsonArray()) return null;
        JsonArray coords = element.getAsJsonArray();
        return new Vec3(coords.get(0).getAsDouble(), coords.get(1).getAsDouble(), coords.get(2).getAsDouble());
    }
}
