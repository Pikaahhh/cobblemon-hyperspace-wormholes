package dev.hyperspacewormholes.wormholes;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;

/**
 * The Megalo Tower's glowing blocks. They have no items, and register before NaturalShapes, which makes slabs of
 * them.
 */
public final class MegaloLights {
    private static final int LIGHT = 13;
    private static final int SHARD_LIGHT = 10;
    public static final Block LIGHT_BLOCK = block("megalo_light", LIGHT, MapColor.COLOR_CYAN);
    public static final Block TREAD = block("megalo_tread", LIGHT, MapColor.COLOR_CYAN);
    public static final Block SHARD = block("megalo_shard", SHARD_LIGHT, MapColor.SNOW);

    private MegaloLights() {}

    public static void register() {}

    private static Block block(String path, int light, MapColor colour) {
        return Registry.register(BuiltInRegistries.BLOCK, Wormholes.id(path), new Block(
                BlockBehaviour.Properties.of().mapColor(colour).strength(1.5f).sound(SoundType.GLASS)
                .lightLevel(state -> light).isValidSpawn((state, level, pos, type) -> false)));
    }
}
