package dev.hyperspacewormholes.wormholes.trainers.rct;

import com.gitlab.srcmc.rctapi.api.models.TrainerModel;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * One data/NAMESPACE/zone_trainers/NAME.json: the people standing in one Ultra world zone, with their positions and
 * facing in game units, NPC class, lines and, for trainers, sight, reward and RCT team. "transform" turns game units
 * into blocks (world = game / scale + offset, repeated every "repeat" blocks like the zones).
 */
public record ZoneTrainerFile(ResourceLocation file, ResourceKey<Level> dimension, double scale, Vec3 offset, int repeat,
                              List<Person> people) {
    public record Lines(String before, String defeat, String after, String talk) {}

    public record Person(String id, ResourceLocation npc, Vec3 game, float facing, double sightRange,
                         double sightHalfWidth, long reward, Lines lines, @Nullable TrainerModel trainer) {
        public boolean battles() {
            return trainer != null;
        }
    }

    public static ZoneTrainerFile parse(ResourceLocation file, JsonObject json, Gson gson) {
        ResourceKey<Level> dimension = ResourceKey.create(Registries.DIMENSION,
                ResourceLocation.parse(GsonHelper.getAsString(json, "dimension")));
        JsonObject transform = GsonHelper.getAsJsonObject(json, "transform");
        JsonObject offset = GsonHelper.getAsJsonObject(transform, "offset");
        Vec3 shift = new Vec3(GsonHelper.getAsDouble(offset, "x", 0), GsonHelper.getAsDouble(offset, "y", 0),
                GsonHelper.getAsDouble(offset, "z", 0));
        List<Person> people = new ArrayList<>();
        for (JsonElement element : GsonHelper.getAsJsonArray(json, "people")) {
            JsonObject person = element.getAsJsonObject();
            JsonObject at = GsonHelper.getAsJsonObject(person, "position");
            JsonObject lines = GsonHelper.getAsJsonObject(person, "lines", new JsonObject());
            JsonObject sight = GsonHelper.getAsJsonObject(person, "sight", new JsonObject());
            TrainerModel trainer = person.has("trainer") ? gson.fromJson(person.get("trainer"), TrainerModel.class) : null;
            people.add(new Person(GsonHelper.getAsString(person, "id"),
                    ResourceLocation.parse(GsonHelper.getAsString(person, "npc")),
                    new Vec3(GsonHelper.getAsDouble(at, "x"), GsonHelper.getAsDouble(at, "y"), GsonHelper.getAsDouble(at, "z")),
                    GsonHelper.getAsFloat(person, "facing", 0),
                    GsonHelper.getAsDouble(sight, "range", 0), GsonHelper.getAsDouble(sight, "halfWidth", 0),
                    GsonHelper.getAsLong(person, "reward", 0),
                    new Lines(line(lines, "before"), line(lines, "defeat"), line(lines, "after"), line(lines, "talk")),
                    trainer));
        }
        return new ZoneTrainerFile(file, dimension, GsonHelper.getAsDouble(transform, "scale"), shift,
                GsonHelper.getAsInt(transform, "repeat", 0), List.copyOf(people));
    }

    private static @Nullable String line(JsonObject lines, String key) {
        return lines.has(key) ? GsonHelper.getAsString(lines, key) : null;
    }

    /** Where a person stands in the zone's first copy, in blocks. */
    public Vec3 world(Person person) {
        return person.game().scale(1 / scale).add(offset);
    }

    /** The person's facing as a Minecraft yaw. */
    public static float yaw(Person person) {
        return -person.facing();
    }

    public double blocks(double gameUnits) {
        return gameUnits / scale;
    }

    /** How far the copy of the zone nearest x, z is from its first copy (a multiple of repeat on each axis). */
    public Vec3 copyNear(Vec3 home, double x, double z) {
        if (repeat <= 0) return Vec3.ZERO;
        return new Vec3(Math.round((x - home.x) / repeat) * (double) repeat, 0, Math.round((z - home.z) / repeat) * (double) repeat);
    }
}
