package dev.hyperspacewormholes.wormholes.modes;

import com.google.gson.JsonObject;
import dev.hyperspacewormholes.wormholes.Wormholes;
import dev.hyperspacewormholes.wormholes.boss.BossCamera;
import dev.hyperspacewormholes.wormholes.ride.UltraZones;
import dev.hyperspacewormholes.wormholes.world.Zone;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.server.*;
import org.jetbrains.annotations.Nullable;

public final class MinibossStages {
    private static final Map<ResourceLocation, Stage> STAGES = new HashMap<>();

    public record Stage(@Nullable Vec3 ultraBeast, Vec3 pokemon, Vec3 player, BossCamera camera) {
        Stage moveTo(Vec3 origin, Vec3 beastPos) {
            if (ultraBeast != null) return new Stage(ultraBeast.add(origin), pokemon.add(origin), player.add(origin), camera);
            Vec3 offset = origin.add(0.5, 0, 0.5).subtract(beastPos);
            BossCamera movedCamera = new BossCamera(camera.position().add(offset), camera.look().add(offset), camera.fov(), camera.facing());
            return new Stage(null, pokemon.add(origin), player.add(origin), movedCamera);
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
        Wormholes.readFiles(server.getResourceManager(), FileToIdConverter.json("miniboss_stages"),
                "[progression] couldn't read miniboss stage {}", (id, json) -> STAGES.put(id, read(json)));
        Wormholes.LOGGER.info("[progression] loaded {} miniboss stages: {}", STAGES.size(), STAGES.keySet());
    }

    private static Stage read(JsonObject json) {
        Vec3 beastPos = BossCamera.getVec(json, "ultra_beast");
        BossCamera camera = BossCamera.read(json);
        if (camera == null) {
            // Older files have the camera's spot next to the others instead of counting from the Ultra Beast
            Vec3 origin = beastPos != null ? beastPos : new Vec3(0.5, 0, 0.5);
            Vec3 position = BossCamera.requireVec(json, "camera").subtract(origin);
            Vec3 look = BossCamera.requireVec(json, "look").subtract(origin);
            float fov = json.has("fov") ? json.get("fov").getAsFloat() : 60f;
            camera = new BossCamera(position, look, fov, BossCamera.Facing.WORLD);
        }
        if (camera.look() == null) throw new IllegalArgumentException("camera needs a look");
        return new Stage(beastPos, BossCamera.requireVec(json, "pokemon"), BossCamera.requireVec(json, "player"), camera);
    }

    static @Nullable Stage find(ServerLevel level, Vec3 beastPos) {
        Stage stage = STAGES.get(level.dimension().location());
        if (stage == null) return null;
        Zone zone = UltraZones.getZone(level);
        if (zone == null) return null;
        BlockPos spot = zone.getNearest(beastPos.x, beastPos.z).spot();
        return spot == null ? null : stage.moveTo(Vec3.atLowerCornerOf(spot), beastPos);
    }
}
