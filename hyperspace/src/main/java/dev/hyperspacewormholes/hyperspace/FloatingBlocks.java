package dev.hyperspacewormholes.hyperspace;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;

// Trees and plants at the edge get cut in half and what's left of them would hang in the air
record FloatingBlocks(ServerLevel level, List<BlockPos> placed) {
    private static final int LEAF_REACH = 6;

    void remove() {
        Set<BlockPos> attached = findAttachedLeaves();
        Deque<BlockPos> toCheck = new ArrayDeque<>(placed);
        for (BlockPos pos : placed) {
            if (!level.getBlockState(pos).is(BlockTags.LEAVES) || attached.contains(pos)) continue;
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), Zones.NO_UPDATES);
            for (Direction side : Direction.values()) toCheck.add(pos.relative(side));
        }
        removeUnsupported(toCheck);
    }

    private Set<BlockPos> findAttachedLeaves() {
        List<BlockPos> reached = new ArrayList<>();
        for (BlockPos pos : placed) {
            if (level.getBlockState(pos).is(BlockTags.LOGS)) reached.add(pos);
        }
        Set<BlockPos> attached = new HashSet<>(reached);
        for (int distance = 0; distance < LEAF_REACH; distance++) {
            List<BlockPos> next = new ArrayList<>();
            for (BlockPos pos : reached) {
                for (Direction side : Direction.values()) {
                    BlockPos leaf = pos.relative(side);
                    if (level.getBlockState(leaf).is(BlockTags.LEAVES) && attached.add(leaf)) next.add(leaf);
                }
            }
            reached = next;
        }
        return attached;
    }

    private void removeUnsupported(Deque<BlockPos> toCheck) {
        for (int checksLeft = placed.size() * 3 + 10000; checksLeft > 0 && !toCheck.isEmpty(); checksLeft--) {
            BlockPos pos = toCheck.poll();
            BlockState state = level.getBlockState(pos);
            if (state.isAir() || !state.getFluidState().isEmpty() && state.getBlock() instanceof LiquidBlock) continue;
            boolean falls = state.getBlock() instanceof FallingBlock && FallingBlock.isFree(level.getBlockState(pos.below()));
            if (!falls && state.canSurvive(level, pos)) continue;
            level.setBlock(pos, state.getFluidState().createLegacyBlock(), Zones.NO_UPDATES);
            for (Direction side : Direction.values()) toCheck.add(pos.relative(side));
        }
    }
}
