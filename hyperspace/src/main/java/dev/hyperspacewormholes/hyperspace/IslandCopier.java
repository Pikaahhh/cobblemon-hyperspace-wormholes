package dev.hyperspacewormholes.hyperspace;

import dev.hyperspacewormholes.hyperspace.GroundScanner.Column;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.jetbrains.annotations.Nullable;

class IslandCopier {
    private static final int RADIUS = 48;
    private static final int SIZE = RADIUS * 2 + 1;
    private static final int OVERHANG = 3;
    private static final int MIN_DEPTH = 4;
    private static final int MIDDLE_DEPTH = 20;
    private static final int PIT_RADIUS = 2;
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    private static final Set<String> SKIPPED_MODS = Set.of("chunkloaders", "rctmod", "waystones", "toms_storage", "storagedrawers",
            "travelersbackpack", "lootr");
    private static final TagKey<Block> NOT_COPIED = TagKey.create(Registries.BLOCK, Hyperspace.id("not_copied"));

    private final ServerLevel hyperspace, from;
    private final BlockPos centre, origin;
    private final int slot;
    private final int minY, maxY;
    private final GroundScanner ground;
    private final BlockState rock, dirt;
    private final Column[][] columns = new Column[SIZE][SIZE];
    private final Map<Long, Integer> bottoms = new HashMap<>();
    private final List<BlockPos> placed = new ArrayList<>();
    private final List<BlockPos> fluids = new ArrayList<>();

    IslandCopier(ServerLevel hyperspace, BlockPos centre, int slot, ServerLevel from, BlockPos origin) {
        this.hyperspace = hyperspace;
        this.centre = centre;
        this.slot = slot;
        this.from = from;
        this.origin = origin;
        minY = from.getMinBuildHeight();
        maxY = from.getMaxBuildHeight() - 1;
        ground = new GroundScanner(from, origin);
        rock = getRock();
        dirt = rock.is(Blocks.STONE) ? Blocks.DIRT.defaultBlockState() : rock;
    }

    private BlockState getRock() {
        if (from.dimension() == Level.NETHER) return Blocks.NETHERRACK.defaultBlockState();
        return (from.dimension() == Level.END ? Blocks.END_STONE : Blocks.STONE).defaultBlockState();
    }

    void copy() {
        int[][] heights = new int[SIZE][SIZE];
        for (int i = 0; i < SIZE; i++) {
            for (int j = 0; j < SIZE; j++) {
                Column column = readColumn(i - RADIUS, j - RADIUS);
                columns[i][j] = column;
                if (column != null) heights[i][j] = column.waterTop();
            }
        }

        // Raise all of the ground then lower it again to fill in small pits
        int[][] filled = spreadHeights(spreadHeights(heights, true), false);
        for (int i = 0; i < SIZE; i++) {
            for (int j = 0; j < SIZE; j++) {
                if (columns[i][j] != null) placeColumn(columns[i][j], i - RADIUS, j - RADIUS, filled[i][j]);
            }
        }
        sealFluids();
        new FloatingBlocks(hyperspace, placed).remove();
    }

    private @Nullable Column readColumn(int dx, int dz) {
        double distance = Zones.getDistance(dx, dz);
        double edge = Zones.getEdgeRadius(slot, dx, dz);
        if (distance > edge + OVERHANG) return null;
        return ground.scan(origin.getX() + dx, origin.getZ() + dz, distance / edge);
    }

    private int[][] spreadHeights(int[][] heights, boolean raise) {
        int[][] result = new int[SIZE][SIZE];
        for (int i = 0; i < SIZE; i++) {
            for (int j = 0; j < SIZE; j++) {
                int height = heights[i][j];
                for (int x = Math.max(0, i - PIT_RADIUS); x <= Math.min(SIZE - 1, i + PIT_RADIUS); x++) {
                    for (int z = Math.max(0, j - PIT_RADIUS); z <= Math.min(SIZE - 1, j + PIT_RADIUS); z++) {
                        if (columns[x][z] == null || !columns[x][z].isInside()) continue;
                        height = raise ? Math.max(height, heights[x][z]) : Math.min(height, heights[x][z]);
                    }
                }
                result[i][j] = height;
            }
        }
        return result;
    }

    private void placeColumn(Column column, int dx, int dz, int filledTo) {
        int x = centre.getX() + dx, z = centre.getZ() + dz;
        boolean isPit = column.isInside() && filledTo > column.waterTop() && column.canFill(filledTo);
        int fill = isPit ? filledTo : column.ground();
        int bottom = getBottom(column);
        bottoms.put(BlockPos.asLong(x, 0, z), bottom);

        BlockPos.MutableBlockPos fromPos = new BlockPos.MutableBlockPos();
        for (int y = Math.max(bottom, minY); y <= Math.min(Math.max(column.top(), fill), maxY); y++) {
            BlockState state = pickBlock(column, fromPos.set(column.x(), y, column.z()), fill);
            if (state.isAir() || shouldSkip(state, fromPos)) continue;
            BlockPos pos = new BlockPos(x, y, z);
            hyperspace.setBlock(pos, state, Zones.NO_UPDATES);
            placed.add(pos);
            if (!state.getFluidState().isEmpty()) fluids.add(pos);
        }

        if (fill == column.ground()) return;
        BlockPos above = new BlockPos(x, fill + 1, z);
        BlockState cover = column.getBlock(column.ground() + 1);
        if (!cover.is(Blocks.SNOW) || !hyperspace.getBlockState(above).isAir()) return;
        hyperspace.setBlock(above, cover, Zones.NO_UPDATES);
        placed.add(above);
    }

    private int getBottom(Column column) {
        if (!column.isInside()) return column.ground() + 1;
        int depth = (int) Math.round(MIDDLE_DEPTH * Math.sqrt(Math.max(0, 1 - column.edgeRatio() * column.edgeRatio())));
        return Math.min(column.ground(), origin.getY()) - MIN_DEPTH - depth;
    }

    private BlockState pickBlock(Column column, BlockPos pos, int fill) {
        int y = pos.getY();
        BlockState state = column.chunk().getBlockState(pos);
        if (!column.isInside() && !state.is(BlockTags.LEAVES)) return AIR;
        if (y < column.ground()) {
            state = replaceUnderground(state);
        } else if (y > column.ground() && y <= fill && isPassable(column, state, pos)) {
            if (y == fill) state = column.getBlock(column.ground());
            else state = y == fill - 1 ? dirt : rock;
        }
        return removeWater(state);
    }

    private static boolean isPassable(Column column, BlockState state, BlockPos pos) {
        return state.isAir() || !state.getFluidState().isEmpty() || state.getCollisionShape(column.chunk(), pos).isEmpty();
    }

    private BlockState replaceUnderground(BlockState state) {
        if (state.isAir() || !state.getFluidState().isEmpty()) return rock;
        String id = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
        if (id.startsWith("raw_") || BiomeTypes.containsAny(id, "ore", "amethyst", "dripstone", "lichen", "cobweb")) return rock;
        return state;
    }

    private static BlockState removeWater(BlockState state) {
        if (!state.getFluidState().is(FluidTags.WATER)) return state;
        return state.hasProperty(BlockStateProperties.WATERLOGGED) ? state.setValue(BlockStateProperties.WATERLOGGED, false) : AIR;
    }

    // Some blocks have a second half without any data of its own. That has to go too
    private boolean shouldSkip(BlockState state, BlockPos pos) {
        if (isNotCopied(state, pos)) return true;
        for (Direction direction : Direction.values()) {
            BlockPos side = pos.relative(direction);
            BlockState other = from.getBlockState(side);
            if (other.is(state.getBlock()) && isNotCopied(other, side)) return true;
        }
        return false;
    }

    private boolean isNotCopied(BlockState state, BlockPos pos) {
        if (state.hasBlockEntity() || state.getMenuProvider(from, pos) != null) return true;
        return state.is(NOT_COPIED) || SKIPPED_MODS.contains(BuiltInRegistries.BLOCK.getKey(state.getBlock()).getNamespace());
    }

    private void sealFluids() {
        for (BlockPos pos : fluids) {
            for (BlockPos side : List.of(pos.below(), pos.north(), pos.south(), pos.east(), pos.west())) {
                if (!hyperspace.getBlockState(side).isAir()) continue;
                int dx = side.getX() - centre.getX(), dz = side.getZ() - centre.getZ();
                int bottom = bottoms.getOrDefault(BlockPos.asLong(side.getX(), 0, side.getZ()), Integer.MAX_VALUE);
                boolean outside = Zones.getDistance(dx, dz) > Zones.getEdgeRadius(slot, dx, dz);
                if (!outside && side.getY() >= bottom && side.getY() >= pos.getY()) continue;
                hyperspace.setBlock(side, rock, Zones.NO_UPDATES);
            }
        }
    }
}
