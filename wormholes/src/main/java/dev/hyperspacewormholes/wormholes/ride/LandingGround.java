package dev.hyperspacewormholes.wormholes.ride;

import java.util.Set;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

final class LandingGround {
    static final int MAX_HEIGHT_GAP = 6;
    static final int SEARCH_RANGE = 128;
    private static final int WATER_SEARCH_RANGE = 256;
    private static final int SEARCH_STEP = 8;
    private static final int LAST_RESORT_RANGE = 2048;
    private static final int MAX_WATER_DISTANCE = 12;
    private static final int NETHER_TOP = 118;
    private static final Set<Block> HAZARDS = Set.of(Blocks.MAGMA_BLOCK, Blocks.CACTUS, Blocks.POWDER_SNOW, Blocks.SWEET_BERRY_BUSH,
            Blocks.LAVA, Blocks.BEDROCK, Blocks.WITHER_ROSE, Blocks.CAMPFIRE, Blocks.SOUL_CAMPFIRE);

    static BlockPos find(ServerLevel level, WormholeDestinations.Plan plan) {
        boolean ceiling = level.dimensionType().hasCeiling();
        if (plan.type() == WormholeType.BLUE && !ceiling) {
            for (int i = 0; i <= WATER_SEARCH_RANGE / SEARCH_STEP * 2; i++) {
                BlockPos found = findSurface(level, getSearchColumn(level, plan, i), false);
                if (found != null && isNearWater(level, found)) return found;
            }
        }

        BlockPos onFluid = null;
        for (int i = 0; i <= SEARCH_RANGE / SEARCH_STEP * 2; i++) {
            BlockPos column = getSearchColumn(level, plan, i);
            BlockPos found;
            if (ceiling) found = findCaveFloor(level, column, getCaveTop(level), level.getMinBuildHeight() + 2);
            else found = findSurface(level, column, false);
            if (found != null) return found;
            if (onFluid == null) onFluid = findSurface(level, column, true);
        }
        if (onFluid != null) return onFluid;
        return findNearCentre(level);
    }

    private static BlockPos getSearchColumn(ServerLevel level, WormholeDestinations.Plan plan, int step) {
        int ahead = (step + 1) / 2 * SEARCH_STEP;
        if (step % 2 == 0) ahead = -ahead;
        BlockPos column = plan.offset(new BlockPos(plan.x(), 0, plan.z()), ahead, 0);
        level.getChunk(column);
        return column;
    }

    private static BlockPos findNearCentre(ServerLevel level) {
        BlockPos centre = BlockPos.ZERO;
        if (level.dimension() == Level.OVERWORLD) centre = level.getSharedSpawnPos();
        for (int radius = 0; radius <= LAST_RESORT_RANGE; radius += 16) {
            int points = Math.max(1, radius / 4);
            for (int i = 0; i < points; i++) {
                BlockPos column = getCirclePos(centre, Math.PI * 2 * i / points, radius);
                level.getChunk(column);
                BlockPos found = findSurface(level, column, false);
                if (found != null) return found;
            }
        }
        return level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, centre);
    }

    private static BlockPos getCirclePos(BlockPos centre, double angle, int radius) {
        return centre.offset((int) Math.round(Math.cos(angle) * radius), 0, (int) Math.round(Math.sin(angle) * radius));
    }

    static boolean isNearWater(ServerLevel level, BlockPos feet) {
        for (int radius = 3; radius <= MAX_WATER_DISTANCE; radius += 3) {
            for (int i = 0; i < 8; i++) {
                BlockPos column = getCirclePos(feet, i * Math.PI / 4, radius);
                int y = level.getHeight(Heightmap.Types.WORLD_SURFACE, column.getX(), column.getZ()) - 1;
                if (level.getFluidState(column.atY(y)).is(FluidTags.WATER)) return true;
            }
        }
        return false;
    }

    private static @Nullable BlockPos findSurface(ServerLevel level, BlockPos column, boolean allowFluid) {
        boolean underwater = UltraWarpRules.isUnderwater(level);
        Heightmap.Types type = underwater ? Heightmap.Types.OCEAN_FLOOR : Heightmap.Types.MOTION_BLOCKING_NO_LEAVES;
        BlockPos feet = level.getHeightmapPos(type, column);
        BlockState below = level.getBlockState(feet.below());
        if (feet.getY() <= level.getMinBuildHeight() + 1) return null;
        if (!underwater && !below.getFluidState().isEmpty()) return allowFluid ? feet : null;
        if (isHazard(below)) return null;
        return feet;
    }

    static int getCaveTop(ServerLevel level) {
        return Math.min(NETHER_TOP, level.getMinBuildHeight() + level.getLogicalHeight() - 6);
    }

    private static @Nullable BlockPos findCaveFloor(ServerLevel level, BlockPos column, int top, int bottom) {
        for (int y = top; y >= bottom; y--) {
            BlockPos feet = column.atY(y);
            BlockState below = level.getBlockState(feet.below());
            if (!below.isFaceSturdy(level, feet.below(), Direction.UP)) continue;
            if (isHazard(below) || !below.getFluidState().isEmpty()) continue;
            boolean hasRoom = level.isEmptyBlock(feet) && level.isEmptyBlock(feet.above()) && level.isEmptyBlock(feet.above(2));
            if (hasRoom) return feet;
        }
        return null;
    }

    static @Nullable BlockPos findNear(ServerLevel level, BlockPos pos) {
        BlockPos ground;
        if (level.dimensionType().hasCeiling()) {
            ground = findCaveFloor(level, pos, pos.getY() + MAX_HEIGHT_GAP, pos.getY() - MAX_HEIGHT_GAP);
        } else {
            ground = findSurface(level, pos, false);
        }
        if (ground == null || Math.abs(ground.getY() - pos.getY()) > MAX_HEIGHT_GAP) return null;
        return ground;
    }

    // No ground gives the same Vec3 back and some callers check for that
    static Vec3 findBelow(ServerLevel level, Vec3 pos) {
        BlockPos feet = BlockPos.containing(pos);
        while (feet.getY() < level.getMaxBuildHeight() - 2 && !isPassable(level, feet)) feet = feet.above();
        while (feet.getY() > level.getMinBuildHeight()) {
            if (isBlocked(level, feet.below())) return new Vec3(pos.x, feet.getY(), pos.z);
            feet = feet.below();
        }
        return pos;
    }

    static boolean isPassable(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()
                && level.getBlockState(pos.above()).getCollisionShape(level, pos.above()).isEmpty();
    }

    static boolean isBlocked(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (!state.getCollisionShape(level, pos).isEmpty()) return true;
        return !state.getFluidState().isEmpty() && !UltraWarpRules.isUnderwater(level);
    }

    static boolean isHazard(BlockState state) {
        return state.is(BlockTags.FIRE) || HAZARDS.contains(state.getBlock());
    }

    // Asks the world generator, so the chunk doesn't have to load
    static int getGeneratedHeight(ServerLevel level, Heightmap.Types type, int x, int z) {
        return level.getChunkSource().getGenerator().getBaseHeight(x, z, type, level, level.getChunkSource().randomState());
    }
}
