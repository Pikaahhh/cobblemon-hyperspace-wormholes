package dev.hyperspacewormholes.hyperspace;

import dev.hyperspacewormholes.wormholes.Wormholes;
import java.util.List;
import java.util.stream.IntStream;
import net.minecraft.core.*;
import net.minecraft.server.level.*;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.*;

public class DistortionSpots {
    static final int UNLOADED = Integer.MIN_VALUE;
    private static final int SPACING = 48;
    private static final int KEEP_CLEAR = 32;
    private static final int SURFACE_RADIUS = 24, SURFACE_DEPTH = 8;
    private static final int LIVED_IN_TICKS = 60 * 60 * 20;

    static boolean isAllowed(ServerLevel level, WorldData data, BlockPos pos, List<ServerPlayer> players) {
        return isOnSurface(level, pos) && !isCrowded(data, pos, players) && !isNearBase(level, pos);
    }

    private static boolean isOnSurface(ServerLevel level, BlockPos pos) {
        if (pos.getY() < level.getSeaLevel()) return false;
        int[] heights = IntStream.range(0, 16).map(i -> {
            double angle = i * Math.PI / 8;
            int reach = i % 2 == 0 ? SURFACE_RADIUS : SURFACE_RADIUS / 2;
            int x = pos.getX() + Mth.floor(Math.cos(angle) * reach);
            int z = pos.getZ() + Mth.floor(Math.sin(angle) * reach);
            return getSurface(level, x, z);
        }).sorted().toArray();
        int middleHeight = heights[8];
        return heights[0] != UNLOADED && pos.getY() >= middleHeight - SURFACE_DEPTH;
    }

    static int getSurface(ServerLevel level, int x, int z) {
        // hasChunk also says yes to land that's still generating and the whole server waits for it
        LevelChunk chunk = level.getChunkSource().getChunkNow(x >> 4, z >> 4);
        if (chunk == null) return UNLOADED;
        return chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x & 15, z & 15) + 1;
    }

    private static boolean isCrowded(WorldData data, BlockPos pos, List<ServerPlayer> players) {
        Vec3 at = Vec3.atBottomCenterOf(pos);
        return data.distortions.stream().anyMatch(other -> other.distanceToSqr(at) < SPACING * SPACING)
                || data.lostItems.stream().anyMatch(door ->
                        door.dim == Level.OVERWORLD && door.base.distanceToSqr(at) < SPACING * SPACING)
                || players.stream().anyMatch(player -> player.distanceToSqr(at) < KEEP_CLEAR * KEEP_CLEAR);
    }

    private static boolean isNearBase(ServerLevel level, BlockPos pos) {
        GameRules rules = level.getServer().getGameRules();
        if (!rules.getBoolean(Wormholes.DISTORTION_AVOID_BASES)) return false;
        if (level.getChunk(pos).getInhabitedTime() >= LIVED_IN_TICKS) return true;
        int distance = rules.getInt(Wormholes.DISTORTION_BASE_DISTANCE);
        for (ServerPlayer player : level.getServer().getPlayerList().getPlayers()) {
            BlockPos home = player.getRespawnPosition();
            if (home == null || player.getRespawnDimension() != level.dimension()) continue;
            double dx = home.getX() - pos.getX(), dz = home.getZ() - pos.getZ();
            if (dx * dx + dz * dz < Mth.square(distance)) return true;
        }
        return false;
    }

    static boolean isFloor(Level level, BlockPos pos) {
        BlockState floor = level.getBlockState(pos.below());
        if (!floor.getFluidState().isEmpty() || floor.is(BlockTags.LEAVES)) return false;
        return floor.isFaceSturdy(level, pos.below(), Direction.UP);
    }

    static boolean hasRoom(Level level, BlockPos pos, Direction facing) {
        Direction side = facing.getClockWise();
        AABB room = AABB.encapsulatingFullBlocks(pos.relative(side, -1),
                pos.relative(side, 1).relative(facing).above(Distortions.WALL_HEIGHT - 1)).deflate(1.0E-3);
        return level.noCollision(room) && !level.containsAnyLiquid(room);
    }
}
