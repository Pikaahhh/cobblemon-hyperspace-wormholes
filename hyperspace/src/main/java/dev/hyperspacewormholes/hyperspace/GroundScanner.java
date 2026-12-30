package dev.hyperspacewormholes.hyperspace;

import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;
import org.jetbrains.annotations.Nullable;

class GroundScanner {
    private static final int COVER_REACH = 4;
    private static final double MIN_COVER = 0.8;
    private static final int PORTAL_HEIGHT = 3;
    private static final int CEILING_LAYERS = 3;
    private static final int CAVE_STEP = 6;
    private static final int CAVE_PLANT_HEIGHT = 32;
    private static final int CAVE_HEIGHT = 40;

    private static final int DENSE_REACH = 2;
    private static final int DENSE_DEPTH = 4;
    private static final double MIN_DENSITY = 0.75;

    private final ServerLevel level;
    private final BlockPos origin;
    private final int minY, maxY;
    private final boolean isCave;

    record Column(ChunkAccess chunk, int x, int z, int ground, int waterTop, int top, double edgeRatio) {
        boolean isInside() {
            return edgeRatio <= 1;
        }

        BlockState getBlock(int y) {
            return chunk.getBlockState(new BlockPos(x, y, z));
        }

        boolean canFill(int fillY) {
            return IntStream.rangeClosed(ground + 1, fillY).mapToObj(this::getBlock)
                    .allMatch(state -> state.isAir() || !state.getFluidState().isEmpty() || state.canBeReplaced());
        }
    }

    GroundScanner(ServerLevel level, BlockPos origin) {
        this.level = level;
        this.origin = origin;
        minY = level.getMinBuildHeight();
        maxY = level.getMaxBuildHeight() - 1;
        isCave = isCovered();
    }

    @Nullable Column scan(int x, int z, double edgeRatio) {
        ChunkAccess chunk = level.getChunk(x >> 4, z >> 4);
        int top = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x & 15, z & 15);
        int ground = isCave ? findCaveFloor(chunk, x, z) : findGround(chunk, x, z, Math.min(top, maxY));
        if (ground <= minY) return null;
        if (isCave) top = findCaveTop(chunk, x, z, ground);

        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int water = ground;
        while (water < top && !chunk.getBlockState(pos.set(x, water + 1, z)).getFluidState().isEmpty()) water++;
        return new Column(chunk, x, z, ground, water, top, edgeRatio);
    }

    private boolean isCovered() {
        if (level.dimensionType().hasCeiling()) return true;
        int covered = 0;
        int total = 0;
        for (int dx = -COVER_REACH; dx <= COVER_REACH; dx += COVER_REACH / 2) {
            for (int dz = -COVER_REACH; dz <= COVER_REACH; dz += COVER_REACH / 2) {
                total++;
                if (hasCeiling(origin.offset(dx, PORTAL_HEIGHT, dz))) covered++;
            }
        }
        return covered >= total * MIN_COVER;
    }

    // It takes a few layers of rock in a row, every house would be a cave without that
    private boolean hasCeiling(BlockPos pos) {
        int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, pos.getX(), pos.getZ());
        int layers = 0;
        for (int y = pos.getY(); y < top && layers < CEILING_LAYERS; y++) {
            layers = isNatural(level.getBlockState(pos.atY(y))) ? layers + 1 : 0;
        }
        return layers >= CEILING_LAYERS;
    }

    private int findCaveFloor(ChunkAccess chunk, int x, int z) {
        int portalY = origin.getY();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, portalY, z);
        int ground = portalY;
        if (!isSolid(chunk, pos)) {
            while (ground > minY && !isSolid(chunk, pos.setY(ground))) ground--;
            return ground;
        }
        while (ground < portalY + CAVE_STEP && isSolid(chunk, pos.setY(ground + 1))) ground++;
        return ground;
    }

    private int findCaveTop(ChunkAccess chunk, int x, int z, int ground) {
        if (ground == origin.getY() + CAVE_STEP) return ground;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, ground, z);
        int top = ground;
        while (top < ground + CAVE_PLANT_HEIGHT && !chunk.getBlockState(pos.setY(top + 1)).isAir()) top++;
        while (top < ground + CAVE_HEIGHT && chunk.getBlockState(pos.setY(top + 1)).isAir()) top++;
        return top;
    }

    private int findGround(ChunkAccess chunk, int x, int z, int top) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int y = top; y > minY; y--) {
            if (isNatural(chunk.getBlockState(pos.set(x, y, z))) && isDense(x, y, z)) return y;
        }
        return minY;
    }

    private boolean isDense(int x, int y, int z) {
        int filled = 0;
        int total = 0;
        for (BlockPos pos : BlockPos.betweenClosed(x - DENSE_REACH, y - DENSE_DEPTH, z - DENSE_REACH,
                x + DENSE_REACH, y - 1, z + DENSE_REACH)) {
            total++;
            if (isSolid(level, pos)) filled++;
        }
        return filled >= total * MIN_DENSITY;
    }

    private static boolean isSolid(BlockGetter level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return !state.getCollisionShape(level, pos).isEmpty() || !state.getFluidState().isEmpty();
    }

    private static boolean isNatural(BlockState state) {
        if (!state.getFluidState().isEmpty()) return false;
        if (state.is(BlockTags.OVERWORLD_CARVER_REPLACEABLES) || state.is(BlockTags.NETHER_CARVER_REPLACEABLES)) return true;
        String id = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
        return id.endsWith("_ore") || id.equals("end_stone");
    }
}
