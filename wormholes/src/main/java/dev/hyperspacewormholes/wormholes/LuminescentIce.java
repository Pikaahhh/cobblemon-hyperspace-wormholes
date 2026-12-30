package dev.hyperspacewormholes.wormholes;

import java.util.List;
import java.util.stream.Stream;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.Mth;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.registries.*;

public final class LuminescentIce {
    private static final int GRADIENT_BASE_Y = 64;
    private static final int GRADIENT_HEIGHT = 8;
    private static final int[] GRADIENT = {0xB3DAA6, 0xAFE6A7, 0xA8E2AB, 0x9DE2AF, 0x8EE3B0, 0x7EDBB3, 0x65D2B6, 0x4FCCC0, 0x49D5DF,
            0x4BC4ED, 0x49A2E2, 0x508CDD, 0x6B8AE1, 0x7D8AE7, 0x9491E4, 0xA177BC, 0xA682B3, 0xAE85B6, 0xAB8AAB, 0xB390AB};
    public static final DeferredBlock<Block> BLOCK = Wormholes.BLOCKS.register("luminescent_ice",
            () -> new HalfTransparentBlock(BlockBehaviour.Properties.of().mapColor(MapColor.ICE).strength(2.8f).friction(0.989f)
                    .sound(SoundType.GLASS).lightLevel(state -> 5).noOcclusion()
                    .isValidSpawn((state, level, pos, type) -> false).isRedstoneConductor((state, level, pos) -> false)));
    public static final DeferredItem<BlockItem> ITEM = Wormholes.ITEMS.registerSimpleBlockItem(BLOCK);

    static void register() {}

    public static List<Block> getBlocks() {
        return Stream.of("", "_slab", "_stairs").map(shape -> BuiltInRegistries.BLOCK.get(BLOCK.getId().withSuffix(shape))).toList();
    }

    public static int getColour(float y) {
        float phase = Mth.positiveModulo(y - GRADIENT_BASE_Y, 2 * GRADIENT_HEIGHT) / (float) GRADIENT_HEIGHT;
        float position = (phase <= 1 ? phase : 2 - phase) * (GRADIENT.length - 1);
        int i = Math.min((int) position, GRADIENT.length - 2);

        int colour = 0xFF;
        for (int shift = 16; shift >= 0; shift -= 8) {
            int from = GRADIENT[i] >> shift & 255;
            int to = GRADIENT[i + 1] >> shift & 255;
            colour = colour << 8 | Math.round(Mth.lerp(position - i, from, to));
        }
        return colour;
    }
}
