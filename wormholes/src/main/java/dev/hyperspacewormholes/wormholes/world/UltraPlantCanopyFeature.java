package dev.hyperspacewormholes.wormholes.world;

import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;

public class UltraPlantCanopyFeature extends CellFeature {
    private static final String ZONE = "plant_282";
    private static final int SPACING = 7;
    private static final double MIN_RADIUS = 2.5;
    private static final double MAX_RADIUS = 4.2;
    private static final double SINK = 0.12;
    private static final double ROUGHNESS = 0.1;
    private static final BlockState LEAVES = Blocks.DARK_OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
    private static final Map<Long, Integer> HEIGHTS = createCache(4096);

    private record Dome(double x, double z, double r) {}

    @Override
    protected void place(WorldGenLevel level, ChunkPos chunk, Ground ground) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (Dome dome : findNearby(chunk, Mth.ceil(MAX_RADIUS) + 1, SPACING, (gx, gz) -> createDome(ground.seed(), gx, gz))) {
            double r = dome.r;
            int minX = Math.max(chunk.getMinBlockX(), Mth.floor(dome.x - r));
            int maxX = Math.min(chunk.getMaxBlockX(), Mth.ceil(dome.x + r));
            int minZ = Math.max(chunk.getMinBlockZ(), Mth.floor(dome.z - r));
            int maxZ = Math.min(chunk.getMaxBlockZ(), Mth.ceil(dome.z + r));
            if (minX > maxX || minZ > maxZ) continue;
            int hx = Mth.floor(dome.x);
            int hz = Mth.floor(dome.z);
            if (!ScatteredZones.hasRoom(level, ZONE, hx, hz, 0)) continue;
            double centreY = getCached(HEIGHTS, ground.seed() ^ ChunkPos.asLong(hx, hz), () -> ground.getHeight(hx, hz)) - r * SINK;
            for (int x = minX; x <= maxX; x++) {
                for (int z = minZ; z <= maxZ; z++) {
                    for (int y = Mth.floor(centreY - r); y <= Mth.ceil(centreY + r); y++) {
                        double dx = (x + 0.5 - dome.x) / r;
                        double dy = (y + 0.5 - centreY) / r;
                        double dz = (z + 0.5 - dome.z) / r;
                        double rough = (mix(hashColumn(x, z) ^ y * 0x632BE59BD9B4E019L) & 0xFFFF) / 65535.0;
                        if (dx * dx + dy * dy + dz * dz > 1 + ROUGHNESS * (rough * 2 - 1)) continue;
                        if (level.isEmptyBlock(pos.set(x, y, z))) level.setBlock(pos, LEAVES, Block.UPDATE_CLIENTS);
                    }
                }
            }
        }
    }

    private static Dome createDome(long seed, int gx, int gz) {
        long h = mix(hashColumn(gx, gz) ^ seed);
        double x = (gx + (h & 0xFF) / 255.0) * SPACING;
        double z = (gz + (h >>> 8 & 0xFF) / 255.0) * SPACING;
        double radius = MIN_RADIUS + (h >>> 16 & 0xFF) / 255.0 * (MAX_RADIUS - MIN_RADIUS);
        return new Dome(x, z, radius);
    }
}
