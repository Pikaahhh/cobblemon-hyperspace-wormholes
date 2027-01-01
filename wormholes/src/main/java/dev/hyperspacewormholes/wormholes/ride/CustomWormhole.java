package dev.hyperspacewormholes.wormholes.ride;

import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import dev.hyperspacewormholes.wormholes.PokemonEntry;
import java.util.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.*;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.util.ExtraCodecs.TagOrElementLocation;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

// pokemon is null if the file doesn't have a list, and empty if nothing should be waiting there
public record CustomWormhole(ResourceLocation id, float[] colour, ResourceKey<Level> dimension, double chance,
                             double fromLightYears, @Nullable List<PokemonEntry> pokemon,
                             boolean leadsToStructures, List<TagOrElementLocation> structures) implements WormholeKind {
    private static final float DEFAULT_CHANCE = 0.1f;

    static CustomWormhole parse(ResourceLocation id, JsonObject json) {
        List<TagOrElementLocation> structures = List.of();
        if (GsonHelper.isArrayNode(json, "structures")) {
            structures = ExtraCodecs.nonEmptyList(ExtraCodecs.TAG_OR_ELEMENT_ID.listOf())
                    .parse(JsonOps.INSTANCE, json.get("structures")).getOrThrow();
        }
        boolean leadsToStructures = !structures.isEmpty() || GsonHelper.getAsBoolean(json, "structures", false);
        String world = leadsToStructures ? "minecraft:overworld" : GsonHelper.getAsString(json, "dimension");
        ResourceLocation dimension = ResourceLocation.parse(world);
        double chance = GsonHelper.getAsFloat(json, "chance", DEFAULT_CHANCE);
        if (chance < 0 || chance > 1) throw new IllegalArgumentException("chance needs to be from 0 to 1");
        List<PokemonEntry> pokemon = null;
        if (json.has("pokemon")) {
            Map<String, PokemonEntry> entries = new LinkedHashMap<>();
            PokemonEntry.readAll(json.getAsJsonArray("pokemon"), entries, id.toString());
            pokemon = PokemonEntry.filterUsable(entries);
        }
        return new CustomWormhole(id, CustomWormholes.readColour(json), ResourceKey.create(Registries.DIMENSION, dimension), chance,
                GsonHelper.getAsFloat(json, "from_light_years", 0), pokemon, leadsToStructures, structures);
    }

    @Override
    public String getId() {
        return id.toString();
    }

    @Override
    public float[] getColour() {
        return colour;
    }
}
