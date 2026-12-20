package dev.hyperspacewormholes.wormholes;

import net.minecraft.util.ColorRGBA;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ColoredFallingBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Function;

/** The Ultra Desert's blocks. They have no items; they come from world generation and /setblock. */
public final class DesertBlocks {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(Wormholes.MOD_ID);
    public static final DeferredBlock<Block> WHITE_SAND = block("white_sand", p -> new ColoredFallingBlock(new ColorRGBA(0xE4DFD3), p),
            BlockBehaviour.Properties.ofFullCopy(Blocks.SAND).mapColor(MapColor.SNOW));
    public static final DeferredBlock<Block> WHITE_SANDSTONE = block("white_sandstone", Block::new,
            BlockBehaviour.Properties.ofFullCopy(Blocks.SANDSTONE).mapColor(MapColor.SNOW));

    private DesertBlocks() {}

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
    }

    private static DeferredBlock<Block> block(String path, Function<BlockBehaviour.Properties, Block> factory, BlockBehaviour.Properties properties) {
        return BLOCKS.registerBlock(path, factory, properties);
    }
}
