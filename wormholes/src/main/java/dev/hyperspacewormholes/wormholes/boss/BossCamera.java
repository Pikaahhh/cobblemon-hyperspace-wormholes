package dev.hyperspacewormholes.wormholes.boss;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/** A boss's battle camera, placed in blocks from the boss's feet. */
public record BossCamera(Vec3 position, @Nullable Vec3 look, float fov, Facing facing) {
    public static final float FOV = 55;
    private static final float MIN_FOV = 5, MAX_FOV = 110;

    public enum Facing {
        TRAINERS, STRAIGHT, WORLD
    }

    public static @Nullable BossCamera read(JsonObject json) {
        if (!json.has("camera") || !json.get("camera").isJsonObject()) return null;
        JsonObject camera = json.getAsJsonObject("camera");
        Vec3 position = vec(camera, "position");
        if (position == null) throw new IllegalArgumentException("camera has no position");
        Vec3 look = vec(camera, "look");
        if (position.equals(look)) throw new IllegalArgumentException("camera looks at its own position");
        float fov = camera.has("fov") ? Math.clamp(camera.get("fov").getAsFloat(), MIN_FOV, MAX_FOV) : FOV;
        Facing facing = camera.has("facing") ? Facing.valueOf(camera.get("facing").getAsString().toUpperCase(Locale.ROOT)) : Facing.TRAINERS;
        return new BossCamera(position, look, fov, facing);
    }

    private static @Nullable Vec3 vec(JsonObject json, String key) {
        if (!json.has(key) || !json.get(key).isJsonArray()) return null;
        JsonArray coords = json.getAsJsonArray(key);
        return new Vec3(coords.get(0).getAsDouble(), coords.get(1).getAsDouble(), coords.get(2).getAsDouble());
    }
}
