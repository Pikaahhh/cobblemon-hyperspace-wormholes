package dev.hyperspacewormholes.wormholes;

import net.minecraft.util.ColorRGBA;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.registries.DeferredBlock;

public final class DesertBlocks {
    public static final DeferredBlock<Block> WHITE_SAND = Wormholes.BLOCKS.register("white_sand",
            () -> new ColoredFallingBlock(new ColorRGBA(0xE4DFD3), Properties.ofFullCopy(Blocks.SAND).mapColor(MapColor.SNOW)));
    public static final DeferredBlock<Block> WHITE_SANDSTONE = Wormholes.BLOCKS.registerSimpleBlock("white_sandstone",
            Properties.ofFullCopy(Blocks.SANDSTONE).mapColor(MapColor.SNOW));

    static void register() {}
}
