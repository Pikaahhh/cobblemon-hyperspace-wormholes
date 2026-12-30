package dev.hyperspacewormholes.wormholes.world;

import dev.hyperspacewormholes.wormholes.DesertBlocks;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.synth.SimplexNoise;

public class UltraDesertSandFeature extends CellFeature {
    private static final int DEPTH = 4;
    private static final double SCALE = 1 / 28.0;
    private static final double WARM_ABOVE = 0.42;
    private static final double PEARL_BELOW = -0.42;
    private static final Map<Long, SimplexNoise> NOISES = new ConcurrentHashMap<>();

    @Override
    protected void place(WorldGenLevel level, ChunkPos chunk, Ground ground) {
        BlockState sand = DesertBlocks.WHITE_SAND.get().defaultBlockState();
        BlockState warmSand = getSandOr("chipped:white_sand", sand);
        BlockState pearlSand = getSandOr("chipped:pearl_sand", sand);
        SimplexNoise noise = NOISES.computeIfAbsent(ground.seed(), seed -> new SimplexNoise(RandomSource.create(seed ^ 0x5A4D5L)));
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int x = chunk.getMinBlockX(); x <= chunk.getMaxBlockX(); x++) {
            for (int z = chunk.getMinBlockZ(); z <= chunk.getMaxBlockZ(); z++) {
                double drift = noise.getValue(x * SCALE, z * SCALE) * 0.8 + noise.getValue(x * SCALE * 4, z * SCALE * 4) * 0.2;
                BlockState newSand = sand;
                if (drift > WARM_ABOVE) newSand = warmSand;
                else if (drift < PEARL_BELOW) newSand = pearlSand;
                int top = ScatteredZones.fitHeight(level, x, z, level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z)) - 1;
                for (int y = top; y > top - DEPTH; y--) {
                    BlockState state = level.getBlockState(pos.set(x, y, z));
                    if ((state.is(Blocks.SAND) || state == sand) && state != newSand) level.setBlock(pos, newSand, Block.UPDATE_CLIENTS);
                }
            }
        }
    }

    private static BlockState getSandOr(String id, BlockState fallback) {
        BlockState state = Zone.getBlock(id);
        return state.isAir() ? fallback : state;
    }
}
