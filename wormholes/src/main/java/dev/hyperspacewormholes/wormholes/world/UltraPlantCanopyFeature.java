package dev.hyperspacewormholes.wormholes.world;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;

import java.util.Map;

/** Generates the domes of leaves on the Ultra Plant's floor. */
public class UltraPlantCanopyFeature extends CellFeature {
    private static final int SPACING = 7;
    private static final double RADIUS_MIN = 2.5, RADIUS_MAX = 4.2, FLAT = 1.0, SINK = 0.12, ROUGH = 0.1;
    private static final BlockState LEAVES = Blocks.DARK_OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
    private static final Map<Long, Integer> HEIGHTS = cache(4096);

    @Override
    public boolean place(WorldGenLevel level, ChunkGenerator chunkGenerator, RandomSource random, BlockPos origin) {
        Ground ground = Ground.of(level, chunkGenerator);
        ChunkPos chunk = new ChunkPos(origin);
        int pad = Mth.ceil(RADIUS_MAX) + 1;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int minGridX = Math.floorDiv(chunk.getMinBlockX() - pad, SPACING), maxGridX = Math.floorDiv(chunk.getMaxBlockX() + pad, SPACING);
        int minGridZ = Math.floorDiv(chunk.getMinBlockZ() - pad, SPACING), maxGridZ = Math.floorDiv(chunk.getMaxBlockZ() + pad, SPACING);
        for (int gx = minGridX; gx <= maxGridX; gx++) {
            for (int gz = minGridZ; gz <= maxGridZ; gz++) {
                long h = mix(hash(gx, gz) ^ ground.seed());
                double cx = (gx + (h & 0xFF) / 255.0) * SPACING, cz = (gz + (h >>> 8 & 0xFF) / 255.0) * SPACING;
                double r = RADIUS_MIN + (h >>> 16 & 0xFF) / 255.0 * (RADIUS_MAX - RADIUS_MIN);
                double ry = r * FLAT;
                int x0 = Math.max(chunk.getMinBlockX(), Mth.floor(cx - r)), x1 = Math.min(chunk.getMaxBlockX(), Mth.ceil(cx + r));
                int z0 = Math.max(chunk.getMinBlockZ(), Mth.floor(cz - r)), z1 = Math.min(chunk.getMaxBlockZ(), Mth.ceil(cz + r));
                if (x0 > x1 || z0 > z1) continue;
                double cy = height(ground, Mth.floor(cx), Mth.floor(cz)) - ry * SINK;
                for (int x = x0; x <= x1; x++) {
                    for (int z = z0; z <= z1; z++) {
                        for (int y = Mth.floor(cy - ry); y <= Mth.ceil(cy + ry); y++) {
                            double dx = (x + 0.5 - cx) / r, dy = (y + 0.5 - cy) / ry, dz = (z + 0.5 - cz) / r;
                            double rough = (mix(hash(x, z) ^ y * 0x632BE59BD9B4E019L) & 0xFFFF) / 65535.0;
                            if (dx * dx + dy * dy + dz * dz > 1 + ROUGH * (rough * 2 - 1)) continue;
                            pos.set(x, y, z);
                            if (level.getBlockState(pos).isAir()) level.setBlock(pos, LEAVES, Block.UPDATE_CLIENTS);
                        }
                    }
                }
            }
        }
        return true;
    }

    private static int height(Ground ground, int x, int z) {
        long key = ground.seed() ^ ChunkPos.asLong(x, z);
        synchronized (HEIGHTS) {
            Integer known = HEIGHTS.get(key);
            if (known != null) return known;
        }
        int height = ground.at(x, z);
        synchronized (HEIGHTS) {
            HEIGHTS.put(key, height);
        }
        return height;
    }
}