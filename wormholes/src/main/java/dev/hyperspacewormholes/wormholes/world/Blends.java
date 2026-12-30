package dev.hyperspacewormholes.wormholes.world;

import com.google.gson.*;
import java.io.*;
import java.util.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

public final class Blends {
    private static final double PATCH_SIZE = 9;
    private static final double PATCH_STRENGTH = 1.4;
    private static final double SPECKLE_STRENGTH = 0.7;
    private static final Map<Block, Block[]> GRADIENTS = new HashMap<>();

    static {
        try (Reader reader = new InputStreamReader(Blends.class.getResourceAsStream("/data/hyperspace_wormholes/blends.json"))) {
            JsonObject blends = JsonParser.parseReader(reader).getAsJsonObject().getAsJsonObject("structures");
            for (Map.Entry<String, JsonElement> blend : blends.entrySet()) {
                List<JsonElement> blocks = blend.getValue().getAsJsonArray().asList();
                GRADIENTS.put(getBlock(blend.getKey()), blocks.stream().map(block -> getBlock(block.getAsString())).toArray(Block[]::new));
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static Block getBlock(String id) {
        return BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse(id)).orElseThrow();
    }

    public static BlockState pickBlock(BlockState state, int x, int y, int z, double height) {
        Block[] gradient = GRADIENTS.get(state.getBlock());
        if (gradient == null) return state;
        int last = gradient.length - 1;
        double patch = getNoise(x / PATCH_SIZE, y / PATCH_SIZE, z / PATCH_SIZE) - 0.5;
        double speckle = CellFeature.toUnit(CellFeature.mix(x * 73856093L ^ y * 19349663L ^ z * 83492791L)) - 0.5;
        double step = Mth.clamp(height, 0, 1) * last + patch * PATCH_STRENGTH + speckle * SPECKLE_STRENGTH;
        return gradient[Mth.clamp((int) Math.round(step), 0, last)].withPropertiesOf(state);
    }

    private static double getNoise(double x, double y, double z) {
        int x0 = Mth.floor(x);
        int y0 = Mth.floor(y);
        int z0 = Mth.floor(z);
        return Mth.lerp3(smoothstep(x - x0), smoothstep(y - y0), smoothstep(z - z0),
                getCornerNoise(x0, y0, z0), getCornerNoise(x0 + 1, y0, z0),
                getCornerNoise(x0, y0 + 1, z0), getCornerNoise(x0 + 1, y0 + 1, z0),
                getCornerNoise(x0, y0, z0 + 1), getCornerNoise(x0 + 1, y0, z0 + 1),
                getCornerNoise(x0, y0 + 1, z0 + 1), getCornerNoise(x0 + 1, y0 + 1, z0 + 1));
    }

    static double smoothstep(double t) {
        return t * t * (3 - 2 * t);
    }

    private static double getCornerNoise(int x, int y, int z) {
        return CellFeature.toUnit(CellFeature.mix(x * 0x9E3779B97F4A7C15L ^ y * 0xC2B2AE3D27D4EB4FL ^ z * 0x165667B19E3779F9L));
    }
}
