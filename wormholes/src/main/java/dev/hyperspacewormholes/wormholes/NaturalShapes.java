package dev.hyperspacewormholes.wormholes;

import java.io.*;
import java.nio.charset.StandardCharsets;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockBehaviour;

public final class NaturalShapes {
    private static final String LIST_FILE = "/data/hyperspace_wormholes/natural_shapes.txt";

    public static void register() {
        try (InputStream in = NaturalShapes.class.getResourceAsStream(LIST_FILE)) {
            String list = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            list.lines().filter(line -> !line.isBlank()).forEach(NaturalShapes::register);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void register(String line) {
        String[] parts = line.trim().split("\\s+");
        ResourceLocation baseId = ResourceLocation.parse(parts[1]);
        Block base = BuiltInRegistries.BLOCK.get(baseId);
        Registry.register(BuiltInRegistries.BLOCK, Wormholes.id(baseId.getPath() + "_" + parts[0]), createBlock(parts[0], base));
    }

    private static Block createBlock(String shape, Block base) {
        // The base's own colour and light can depend on states that a slab doesn't have
        int light = base.defaultBlockState().getLightEmission();
        BlockBehaviour.Properties properties = BlockBehaviour.Properties.ofFullCopy(base)
                .mapColor(base.defaultMapColor()).lightLevel(state -> light);
        return switch (shape) {
            case "slab" -> new SlabBlock(properties);
            case "stairs" -> new StairBlock(base.defaultBlockState(), properties);
            case "wall" -> new WallBlock(properties.forceSolidOn());
            case "fence" -> new FenceBlock(properties);
            default -> throw new IllegalStateException("unknown shape in " + LIST_FILE + ": " + shape);
        };
    }
}
