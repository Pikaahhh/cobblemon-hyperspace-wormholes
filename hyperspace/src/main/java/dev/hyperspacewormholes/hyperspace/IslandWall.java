package dev.hyperspacewormholes.hyperspace;

import dev.hyperspacewormholes.hyperspace.Distortions.Wall;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import org.jetbrains.annotations.Nullable;

public class IslandWall {
    private static final int HEIGHT = Distortions.WALL_HEIGHT;
    private static final int MIN_EDGE_DISTANCE = 4;
    private static final int SEARCH_RADIUS = 44;
    private static final int CLEAR_DISTANCE = 12;
    private static final int ENOUGH_ROOM = 5;
    private static final int MAX_STEP = 2;
    private static final double CLEAR_SCORE = 1.0E5;
    private static final double CRAMPED_PENALTY = 1.0E9;
    private static final List<TagKey<Block>> NATURAL_TAGS = List.of(BlockTags.DIRT, BlockTags.BASE_STONE_OVERWORLD,
            BlockTags.BASE_STONE_NETHER, BlockTags.SAND, BlockTags.TERRACOTTA);
    private static final Set<Block> NATURAL_BLOCKS = Set.of(Blocks.GRAVEL, Blocks.SANDSTONE, Blocks.RED_SANDSTONE, Blocks.SNOW_BLOCK,
            Blocks.CLAY);

    public static void placePortal(ServerLevel level, BlockPos centre, int slot, Zones.Zone zone) {
        if (zone.normalX == 0 && zone.normalZ == 0) return;
        Wall wall = findWall(level, centre, slot, zone.x, zone.z);
        if (wall == null) wall = buildWall(level, zone);
        if (wall != null) zone.setPortal(wall.base(), wall.normal());
        zone.arriveInFront(Trips.ARRIVAL_DISTANCE);
    }

    // The lowest score wins. More open space always beats being closer, and a cramped spot is only used when that's all there is
    private static @Nullable Wall findWall(ServerLevel level, BlockPos centre, int slot, double nearX, double nearZ) {
        Wall best = null;
        double bestScore = Double.MAX_VALUE;
        for (int dx = -SEARCH_RADIUS; dx <= SEARCH_RADIUS; dx++) {
            for (int dz = -SEARCH_RADIUS; dz <= SEARCH_RADIUS; dz++) {
                BlockPos column = centre.offset(dx, 0, dz);
                if (!onIsland(centre, slot, column, MIN_EDGE_DISTANCE)) continue;
                BlockPos pos = column.atY(getSurfaceHeight(level, column));
                for (Direction facing : Direction.Plane.HORIZONTAL) {
                    int wallTop = getSurfaceHeight(level, pos.relative(facing.getOpposite()));
                    if (wallTop < pos.getY() + HEIGHT || !isWall(level, pos, facing)) continue;
                    int clear = countClearBlocks(level, centre, slot, pos, facing);
                    double score = pos.distToCenterSqr(nearX, pos.getY() + 0.5, nearZ) - clear * CLEAR_SCORE;
                    if (clear < ENOUGH_ROOM) score += CRAMPED_PENALTY;
                    if (score >= bestScore) continue;
                    best = new Wall(pos, facing);
                    bestScore = score;
                }
            }
        }
        return best;
    }

    private static int countClearBlocks(ServerLevel level, BlockPos centre, int slot, BlockPos pos, Direction facing) {
        int columns = 0;
        for (int ahead = 1; ahead <= CLEAR_DISTANCE; ahead++) {
            for (int across = -1; across <= 1; across++) {
                BlockPos column = pos.relative(facing, ahead).relative(facing.getClockWise(), across);
                if (!onIsland(centre, slot, column, 1)) continue;
                if (Math.abs(getSurfaceHeight(level, column) - pos.getY()) <= MAX_STEP) columns++;
            }
        }
        return columns / 3;
    }

    private static boolean onIsland(BlockPos centre, int slot, BlockPos column, int inset) {
        int dx = column.getX() - centre.getX(), dz = column.getZ() - centre.getZ();
        return Math.sqrt(dx * dx + dz * dz) <= Zones.getEdgeRadius(slot, Math.atan2(dz, dx)) - inset;
    }

    private static int getSurfaceHeight(ServerLevel level, BlockPos column) {
        return level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column.getX(), column.getZ());
    }

    private static boolean isWall(ServerLevel level, BlockPos pos, Direction facing) {
        return DistortionSpots.isFloor(level, pos.relative(facing)) && Distortions.isWall(level, pos, facing);
    }

    private static @Nullable Wall buildWall(ServerLevel level, Zones.Zone zone) {
        Direction facing = Direction.getNearest(zone.normalX, 0, zone.normalZ);
        Direction side = facing.getClockWise();
        BlockPos pos = BlockPos.containing(zone.portalX, zone.portalY, zone.portalZ);
        BlockState ground = level.getBlockState(pos.below());
        BlockState under = level.getBlockState(pos.below(2));
        boolean useGround = isNatural(level, pos.below(), ground);
        boolean useUnder = isNatural(level, pos.below(2), under);
        if (!useGround && !useUnder) return null;
        if (!ground.isFaceSturdy(level, pos.below(), Direction.UP) || !DistortionSpots.hasRoom(level, pos, facing)) return null;

        BlockState top = useGround ? ground : under;
        BlockState fill = useUnder ? under : ground;
        for (int across = -1; across <= 1; across++) {
            for (int back = 1; back <= 2; back++) {
                BlockPos column = pos.relative(side, across).relative(facing.getOpposite(), back);
                for (int down = 1; down <= 6 && level.getBlockState(column.below(down)).canBeReplaced(); down++) {
                    level.setBlock(column.below(down), fill, Zones.NO_UPDATES);
                }
                for (int up = 0; up < HEIGHT; up++) {
                    BlockPos blockPos = column.above(up);
                    if (level.getBlockState(blockPos).canBeReplaced()) {
                        level.setBlock(blockPos, up == HEIGHT - 1 ? top : fill, Zones.NO_UPDATES);
                    }
                }
            }
        }
        return isWall(level, pos, facing) ? new Wall(pos, facing) : null;
    }

    private static boolean isNatural(ServerLevel level, BlockPos pos, BlockState state) {
        if (!state.isCollisionShapeFullBlock(level, pos) || state.hasBlockEntity()) return false;
        return NATURAL_BLOCKS.contains(state.getBlock()) || NATURAL_TAGS.stream().anyMatch(state::is);
    }
}
