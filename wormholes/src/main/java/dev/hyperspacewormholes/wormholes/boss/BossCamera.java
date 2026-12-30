package dev.hyperspacewormholes.wormholes.boss;

import com.google.gson.*;
import java.util.Locale;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

// Both in blocks from the boss's feet. z goes towards the trainers unless it's facing WORLD
public record BossCamera(Vec3 position, @Nullable Vec3 look, float fov, Facing facing) {
    public static final float FOV = 55;

    public enum Facing { TRAINERS, STRAIGHT, WORLD }

    public static @Nullable BossCamera read(JsonObject json) {
        if (!(json.get("camera") instanceof JsonObject camera)) return null;
        Vec3 position = requireVec(camera, "position");
        Vec3 look = getVec(camera, "look");
        if (position.equals(look)) throw new IllegalArgumentException("camera looks at its own position");
        float fov = camera.has("fov") ? Math.clamp(camera.get("fov").getAsFloat(), 5, 110) : FOV;
        String facing = camera.has("facing") ? camera.get("facing").getAsString() : "trainers";
        return new BossCamera(position, look, fov, Facing.valueOf(facing.toUpperCase(Locale.ROOT)));
    }

    public static Vec3 requireVec(JsonObject json, String key) {
        Vec3 value = getVec(json, key);
        if (value == null) throw new IllegalArgumentException("missing " + key);
        return value;
    }

    public static @Nullable Vec3 getVec(JsonObject json, String key) {
        if (!(json.get(key) instanceof JsonArray values)) return null;
        return new Vec3(values.get(0).getAsDouble(), values.get(1).getAsDouble(), values.get(2).getAsDouble());
    }
}
