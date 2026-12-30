package dev.hyperspacewormholes.wormholes.ride;

import dev.hyperspacewormholes.wormholes.ride.WormholeDestinations.Arrival;
import java.util.*;
import java.util.function.Consumer;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

final class LandingClearing {
    private static final int RADIUS = 14;
    private static final int CLEAR_BELOW = 2;
    private static final int CLEAR_ABOVE = 30;
    private static final int MAX_TREE_LOGS = 12_000;
    // Leaves further away from a log than this decay in Minecraft
    private static final int LEAF_REACH = 6;
    private static final int TREE_CHECK_LOGS = 64;
    private static final List<TagKey<Block>> BUILT_TAGS = List.of(BlockTags.PLANKS, BlockTags.STAIRS, BlockTags.SLABS,
            BlockTags.WALLS, BlockTags.FENCES, BlockTags.FENCE_GATES, BlockTags.DOORS, BlockTags.TRAPDOORS, BlockTags.WOOL,
            BlockTags.WOOL_CARPETS, BlockTags.CROPS, BlockTags.RAILS, BlockTags.BUTTONS, BlockTags.PRESSURE_PLATES,
            BlockTags.CANDLES, BlockTags.IMPERMEABLE);
    private static final Set<Block> BUILT_BLOCKS = Set.of(Blocks.FARMLAND, Blocks.DIRT_PATH, Blocks.TORCH,
            Blocks.WALL_TORCH, Blocks.LANTERN, Blocks.GLASS_PANE, Blocks.LADDER, Blocks.SCAFFOLDING);
    private static final List<TagKey<Block>> VEGETATION_TAGS = List.of(BlockTags.LEAVES, BlockTags.LOGS, BlockTags.FLOWERS,
            BlockTags.SAPLINGS, BlockTags.REPLACEABLE_BY_TREES, BlockTags.WART_BLOCKS, BlockTags.CAVE_VINES);
    private static final Set<Block> VEGETATION_BLOCKS = Set.of(Blocks.BAMBOO, Blocks.SUGAR_CANE, Blocks.CACTUS,
            Blocks.SWEET_BERRY_BUSH, Blocks.BROWN_MUSHROOM, Blocks.RED_MUSHROOM, Blocks.BROWN_MUSHROOM_BLOCK,
            Blocks.RED_MUSHROOM_BLOCK, Blocks.MUSHROOM_STEM, Blocks.SHROOMLIGHT, Blocks.CRIMSON_FUNGUS, Blocks.WARPED_FUNGUS,
            Blocks.WEEPING_VINES, Blocks.WEEPING_VINES_PLANT, Blocks.TWISTING_VINES, Blocks.TWISTING_VINES_PLANT,
            Blocks.CHORUS_PLANT, Blocks.CHORUS_FLOWER, Blocks.AZALEA, Blocks.FLOWERING_AZALEA, Blocks.MOSS_CARPET,
            Blocks.PUMPKIN, Blocks.MELON);

    static Arrival clear(Arrival arrival) {
        ServerLevel level = arrival.level();
        if (!UltraPlantLightning.isUltraPlant(level)) clearAround(level, BlockPos.containing(arrival.pos()));
        return new Arrival(level, LandingGround.findBelow(level, arrival.pos()), arrival.yaw(), arrival.plan());
    }

    private static void clearAround(ServerLevel level, BlockPos centre) {
        List<BlockPos> cutLogs = new ArrayList<>();
        List<BlockPos> cutLeaves = new ArrayList<>();
        for (int dx = -RADIUS; dx <= RADIUS; dx++) {
            for (int dz = -RADIUS; dz <= RADIUS; dz++) {
                if (dx * dx + dz * dz <= RADIUS * RADIUS) clearColumn(level, centre.offset(dx, 0, dz), cutLogs, cutLeaves);
            }
        }
        if (!cutLogs.isEmpty() || !cutLeaves.isEmpty()) removeWholeTrees(level, cutLogs, cutLeaves);
    }

    private static void clearColumn(ServerLevel level, BlockPos column, List<BlockPos> cutLogs, List<BlockPos> cutLeaves) {
        int terrainTop =
                LandingGround.getGeneratedHeight(level, Heightmap.Types.OCEAN_FLOOR_WG, column.getX(), column.getZ());
        for (int y = Math.max(terrainTop, column.getY() - CLEAR_BELOW); y <= column.getY() + CLEAR_ABOVE; y++) {
            BlockPos pos = column.atY(y);
            BlockState state = level.getBlockState(pos);
            boolean isLiquid = !state.getFluidState().isEmpty() && !state.hasProperty(BlockStateProperties.WATERLOGGED);
            if (state.isAir() || isLiquid) continue;
            if (state.is(BlockTags.LOGS)) {
                if (!isTreeLog(level, pos)) continue;
                cutLogs.add(pos);
            } else if (isNaturalLeaves(state)) {
                cutLeaves.add(pos);
            } else if (state.is(BlockTags.LEAVES) || isBuilt(level, pos, state)) {
                continue;
            }
            level.setBlock(pos, getEmptyBlock(level), Block.UPDATE_ALL);
        }
    }

    private static void removeWholeTrees(ServerLevel level, List<BlockPos> cutLogs, List<BlockPos> cutLeaves) {
        Set<BlockPos> seen = new HashSet<>(cutLogs);
        Deque<BlockPos> logs = new ArrayDeque<>();
        for (BlockPos cut : cutLogs) queueLogsAround(level, cut, seen, logs);
        findLeavesAround(level, cutLeaves, log -> {
            if (seen.add(log)) logs.add(log);
        });

        List<BlockPos> cut = new ArrayList<>(cutLogs);
        while (!logs.isEmpty() && cut.size() < cutLogs.size() + MAX_TREE_LOGS) {
            BlockPos log = logs.poll();
            if (!level.getBlockState(log).is(BlockTags.LOGS)) continue;
            level.setBlock(log, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            cut.add(log);
            queueLogsAround(level, log, seen, logs);
        }

        cut.addAll(cutLeaves);
        Set<BlockPos> canopy = findLeavesAround(level, cut, log -> {});
        if (canopy.isEmpty()) return;
        BoundingBox around = BoundingBox.encapsulatingPositions(canopy).orElseThrow().inflatedBy(LEAF_REACH);
        List<BlockPos> standingLogs = BlockPos.betweenClosedStream(around)
                .filter(pos -> level.getBlockState(pos).is(BlockTags.LOGS)).map(BlockPos::immutable).toList();
        for (BlockPos leaf : canopy) {
            if (standingLogs.stream().anyMatch(log -> leaf.distManhattan(log) <= LEAF_REACH)) continue;
            level.setBlock(leaf, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        }
    }

    private static void queueLogsAround(ServerLevel level, BlockPos centre, Set<BlockPos> seen, Deque<BlockPos> queue) {
        for (BlockPos nearby : BlockPos.betweenClosed(centre.offset(-1, -1, -1), centre.offset(1, 1, 1))) {
            BlockPos pos = nearby.immutable();
            if (seen.add(pos) && level.getBlockState(pos).is(BlockTags.LOGS)) queue.add(pos);
        }
    }

    private static Set<BlockPos> findLeavesAround(ServerLevel level, List<BlockPos> cut, Consumer<BlockPos> foundLog) {
        Map<BlockPos, Integer> distances = new HashMap<>();
        cut.forEach(pos -> distances.put(pos, 0));
        Deque<BlockPos> queue = new ArrayDeque<>(cut);
        while (!queue.isEmpty()) {
            BlockPos pos = queue.poll();
            for (Direction side : Direction.values()) {
                BlockPos next = pos.relative(side);
                BlockState state = level.getBlockState(next);
                if (state.is(BlockTags.LOGS)) foundLog.accept(next);
                if (!isNaturalLeaves(state) || distances.get(pos) >= LEAF_REACH || distances.containsKey(next)) continue;
                distances.put(next, distances.get(pos) + 1);
                queue.add(next);
            }
        }
        cut.forEach(distances::remove);
        return distances.keySet();
    }

    private static boolean isNaturalLeaves(BlockState state) {
        return state.is(BlockTags.LEAVES) && !state.getOptionalValue(LeavesBlock.PERSISTENT).orElse(false);
    }

    private static boolean isTreeLog(ServerLevel level, BlockPos start) {
        Set<BlockPos> seen = new HashSet<>(Set.of(start));
        Deque<BlockPos> queue = new ArrayDeque<>(seen);
        while (!queue.isEmpty() && seen.size() <= TREE_CHECK_LOGS) {
            BlockPos log = queue.poll();
            for (BlockPos nearby : BlockPos.betweenClosed(log.offset(-1, -1, -1), log.offset(1, 1, 1))) {
                BlockState state = level.getBlockState(nearby);
                if (isNaturalLeaves(state)) return true;
                if (state.is(BlockTags.LOGS) && seen.add(nearby.immutable())) queue.add(nearby.immutable());
            }
        }
        return false;
    }

    static boolean isBuilt(ServerLevel level, BlockPos pos, BlockState state) {
        if (state.hasBlockEntity() || matchesAny(state, BUILT_TAGS, BUILT_BLOCKS)) return true;
        return level.structureManager().getStructureWithPieceAt(pos, structure -> true).isValid();
    }

    private static boolean matchesAny(BlockState state, List<TagKey<Block>> tags, Set<Block> blocks) {
        return blocks.contains(state.getBlock()) || tags.stream().anyMatch(state::is);
    }

    static boolean isClearableGrowth(BlockState state) {
        if (isNaturalLeaves(state)) return true;
        if (state.isAir() || !state.getFluidState().isEmpty()) return false;
        return state.is(BlockTags.REPLACEABLE_BY_TREES) || state.is(Blocks.CHORUS_PLANT) || state.is(Blocks.CHORUS_FLOWER);
    }

    static boolean isVegetation(BlockState state) {
        return !state.isAir() && state.getFluidState().isEmpty() && matchesAny(state, VEGETATION_TAGS, VEGETATION_BLOCKS);
    }

    static BlockState getEmptyBlock(Level level) {
        return (UltraWarpRules.isUnderwater(level) ? Blocks.WATER : Blocks.AIR).defaultBlockState();
    }
}
