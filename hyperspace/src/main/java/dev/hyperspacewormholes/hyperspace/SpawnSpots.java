package dev.hyperspacewormholes.hyperspace;

import java.util.List;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.*;
import org.jetbrains.annotations.Nullable;

public class SpawnSpots {
    private static final int TRIES = 12;
    private static final int RANGE = 12;
    private static final int MIN_DISTANCE = 4;
    private static final int BOSS_SPACING = 5;

    static @Nullable BlockPos findNear(ServerLevel level, BlockPos centre, EntityDimensions size, RandomSource random) {
        for (int attempt = 0; attempt < TRIES; attempt++) {
            int dx = random.nextInt(2 * RANGE + 1) - RANGE;
            int dz = random.nextInt(2 * RANGE + 1) - RANGE;
            if (dx * dx + dz * dz < MIN_DISTANCE * MIN_DISTANCE) continue;
            for (int dy = 6; dy >= -8; dy--) {
                BlockPos ground = centre.offset(dx, dy, dz);
                if (!canStandAt(level, ground)) continue;
                BlockPos pos = findRoom(level, ground, size.width(), size.height());
                if (pos != null) return pos;
            }
        }
        return null;
    }

    // Bosses always have to spawn, so if it's too tight everywhere this picks the spot with the most room
    static @Nullable BlockPos findForBoss(ServerLevel level, BlockPos centre, EntityDimensions size, List<BlockPos> usedPositions) {
        BlockPos best = null;
        float bestRoom = -1;
        for (int radius = 0; radius <= RANGE; radius++) {
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != radius) continue;
                    for (int dy = 8; dy >= -8; dy--) {
                        BlockPos ground = centre.offset(dx, dy, dz);
                        if (usedPositions.stream().anyMatch(other -> other.distSqr(ground) < BOSS_SPACING * BOSS_SPACING)) break;
                        if (!canStandAt(level, ground)) continue;
                        for (float room = 1; room > bestRoom; room -= 0.25f) {
                            BlockPos pos = findRoom(level, ground, size.width() * room, size.height() * room);
                            if (pos == null) continue;
                            if (room == 1) return pos;
                            best = pos;
                            bestRoom = room;
                        }
                    }
                }
            }
        }
        return best;
    }

    private static @Nullable BlockPos findRoom(ServerLevel level, BlockPos ground, float width, float height) {
        // Wide Pokemon can stand on a step next to the spot, otherwise they'd hardly ever fit on a slope
        for (int up = 0; up <= Math.round(width / 2); up++) {
            AABB box = EntityDimensions.scalable(width, height).makeBoundingBox(Vec3.atBottomCenterOf(ground.above(up)));
            if (level.noBlockCollision(null, box)) return ground.above(up);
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
