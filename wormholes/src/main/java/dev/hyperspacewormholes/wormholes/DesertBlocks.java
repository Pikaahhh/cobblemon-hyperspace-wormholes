package dev.hyperspacewormholes.wormholes;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.ColorRGBA;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.level.material.MapColor;

public final class DesertBlocks {
    public static final Block WHITE_SAND = add("white_sand",
            new ColoredFallingBlock(new ColorRGBA(0xE4DFD3), Properties.ofFullCopy(Blocks.SAND).mapColor(MapColor.SNOW)));
    public static final Block WHITE_SANDSTONE = add("white_sandstone",
            new Block(Properties.ofFullCopy(Blocks.SANDSTONE).mapColor(MapColor.SNOW)));

    public static void register() {}

    private static Block add(String path, Block block) {
        return Registry.register(BuiltInRegistries.BLOCK, Wormholes.id(path), block);
    }
}
