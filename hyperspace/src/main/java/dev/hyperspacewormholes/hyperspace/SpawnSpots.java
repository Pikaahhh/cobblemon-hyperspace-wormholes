package dev.hyperspacewormholes.hyperspace;

import java.util.List;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

public class SpawnSpots {
    private static final int TRIES = 12;
    private static final int RANGE = 12;
    private static final int MIN_DISTANCE = 4;
    private static final int LEGENDARY_SPACING = 5;

    static @Nullable BlockPos findNear(ServerLevel level, BlockPos centre, RandomSource random) {
        for (int attempt = 0; attempt < TRIES; attempt++) {
            int dx = random.nextInt(2 * RANGE + 1) - RANGE;
            int dz = random.nextInt(2 * RANGE + 1) - RANGE;
            if (dx * dx + dz * dz < MIN_DISTANCE * MIN_DISTANCE) continue;
            for (int dy = 6; dy >= -8; dy--) {
                BlockPos pos = centre.offset(dx, dy, dz);
                if (canStandAt(level, pos)) return pos;
            }
        }
        return null;
    }

    static @Nullable BlockPos findInMiddle(ServerLevel level, BlockPos centre, List<BlockPos> usedPositions) {
        for (int radius = 0; radius <= RANGE; radius++) {
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != radius) continue;
                    for (int dy = 8; dy >= -8; dy--) {
                        BlockPos pos = centre.offset(dx, dy, dz);
                        if (usedPositions.stream().anyMatch(other -> other.distSqr(pos) < LEGENDARY_SPACING * LEGENDARY_SPACING)) break;
                        if (canStandAt(level, pos)) return pos;
                    }
                }
            }
        }
        return null;
    }

    private static boolean canStandAt(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP)
                && isOpen(level, pos) && isOpen(level, pos.above());
    }

    private static boolean isOpen(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.getCollisionShape(level, pos).isEmpty() && state.getFluidState().isEmpty();
    }
}
