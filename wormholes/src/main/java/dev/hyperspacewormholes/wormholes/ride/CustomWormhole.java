package dev.hyperspacewormholes.wormholes.ride;

import com.google.gson.JsonObject;
import dev.hyperspacewormholes.wormholes.PokemonEntry;
import java.util.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.*;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

// pokemon is null if the file doesn't have a list, and empty if nothing should be waiting there
public record CustomWormhole(ResourceLocation id, float[] colour, ResourceKey<Level> dimension, double chance,
                             double fromLightYears, @Nullable List<PokemonEntry> pokemon) implements WormholeKind {
    private static final float DEFAULT_CHANCE = 0.1f;

    static CustomWormhole parse(ResourceLocation id, JsonObject json) {
        ResourceLocation dimension = ResourceLocation.parse(GsonHelper.getAsString(json, "dimension"));
        double chance = GsonHelper.getAsFloat(json, "chance", DEFAULT_CHANCE);
        if (chance < 0 || chance > 1) throw new IllegalArgumentException("chance needs to be from 0 to 1");
        List<PokemonEntry> pokemon = null;
        if (json.has("pokemon")) {
            Map<String, PokemonEntry> entries = new LinkedHashMap<>();
            PokemonEntry.readAll(json.getAsJsonArray("pokemon"), entries, id.toString());
            pokemon = PokemonEntry.filterUsable(entries);
        }
        return new CustomWormhole(id, CustomWormholes.readColour(json), ResourceKey.create(Registries.DIMENSION, dimension), chance,
                GsonHelper.getAsFloat(json, "from_light_years", 0), pokemon);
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
