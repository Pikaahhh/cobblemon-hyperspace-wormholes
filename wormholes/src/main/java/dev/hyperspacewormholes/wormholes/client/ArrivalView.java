package dev.hyperspacewormholes.wormholes.client;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.Heightmap;

final class ArrivalView {
    private static final int LOADED_CHUNKS = 4, DRAWN_CHUNKS = 3;
    private static final int HEIGHT_RANGE = 24;
    private static final int MIN_TICKS = 2;
    private static final int BUILD_TICKS = 12;
    private static final int MAX_TICKS = 100;
    private static int waitedTicks;
    private static int loadedTicks;

    static void reset() {
        waitedTicks = 0;
        loadedTicks = 0;
    }

    static boolean isReady(Minecraft mc) {
        waitedTicks++;
        if (waitedTicks >= MAX_TICKS) return true;
        loadedTicks = mc.player != null && areChunksLoaded(mc) ? loadedTicks + 1 : 0;
        if (loadedTicks < MIN_TICKS) return false;
        return loadedTicks >= BUILD_TICKS || mc.levelRenderer.hasRenderedAllSections() || isMostlyDrawn(mc);
    }

    private static boolean areChunksLoaded(Minecraft mc) {
        ChunkPos playerChunk = mc.player.chunkPosition();
        int reach = Math.min(LOADED_CHUNKS, mc.options.getEffectiveRenderDistance());
        return ChunkPos.rangeClosed(playerChunk, reach)
                .allMatch(chunk -> chunk.distanceSquared(playerChunk) > reach * reach || mc.level.hasChunk(chunk.x, chunk.z));
    }

    // Chunks behind you never get drawn and this would wait forever
    private static boolean isMostlyDrawn(Minecraft mc) {
        BlockPos playerPos = mc.player.blockPosition();
        float yaw = mc.player.getYRot() * Mth.DEG_TO_RAD;
        int inView = 0;
        int drawn = 0;
        for (int dx = -DRAWN_CHUNKS; dx <= DRAWN_CHUNKS; dx++) {
            for (int dz = -DRAWN_CHUNKS; dz <= DRAWN_CHUNKS; dz++) {
                if (dx * dx + dz * dz > DRAWN_CHUNKS * DRAWN_CHUNKS || dz * Mth.cos(yaw) - dx * Mth.sin(yaw) < 0) continue;
                BlockPos pos = playerPos.offset(dx * 16, 0, dz * 16);
                int surface = mc.level.getHeight(Heightmap.Types.WORLD_SURFACE, pos.getX(), pos.getZ()) - 1;
                pos = pos.atY(Mth.clamp(surface, playerPos.getY() - HEIGHT_RANGE, playerPos.getY() + HEIGHT_RANGE));
                if (mc.level.isOutsideBuildHeight(pos)) continue;
                inView++;
                if (mc.levelRenderer.isSectionCompiled(pos)) drawn++;
            }
        }
        return drawn >= inView * 0.75f;
    }
}
