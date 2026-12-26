package dev.hyperspacewormholes.wormholes.client;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.Heightmap;

/** Keeps the screen white after a ride until the new world has been drawn. */
final class ArrivalView {
    private static final int CHUNKS = 4, DRAWN_CHUNKS = 3;
    private static final int LEAST_TICKS = 2, BUILD_TICKS = 12, MOST_TICKS = 100;
    private static final float DRAWN_SHARE = 0.75f;
    private static final int HEIGHT_RANGE = 24;

    private static int waitedTicks, loadedTicks;

    private ArrivalView() {}

    static void reset() {
        waitedTicks = loadedTicks = 0;
    }

    static boolean ready(Minecraft mc) {
        if (++waitedTicks >= MOST_TICKS) return true;
        if (mc.level == null || mc.player == null || !chunksLoaded(mc)) {
            loadedTicks = 0;
            return false;
        }
        loadedTicks++;
        if (loadedTicks >= BUILD_TICKS) return true;
        return loadedTicks >= LEAST_TICKS && (mc.levelRenderer.hasRenderedAllSections() || mostlyDrawn(mc));
    }

    private static boolean chunksLoaded(Minecraft mc) {
        ChunkPos at = mc.player.chunkPosition();
        int reach = Math.min(CHUNKS, mc.options.getEffectiveRenderDistance());
        for (int dx = -reach; dx <= reach; dx++) {
            for (int dz = -reach; dz <= reach; dz++) {
                if (dx * dx + dz * dz <= reach * reach && !mc.level.hasChunk(at.x + dx, at.z + dz)) return false;
            }
        }
        return true;
    }

    private static boolean mostlyDrawn(Minecraft mc) {
        BlockPos at = mc.player.blockPosition();
        float yaw = mc.player.getYRot() * Mth.DEG_TO_RAD;
        float lookX = -Mth.sin(yaw), lookZ = Mth.cos(yaw);
        int seen = 0, built = 0;
        for (int dx = -DRAWN_CHUNKS; dx <= DRAWN_CHUNKS; dx++) {
            for (int dz = -DRAWN_CHUNKS; dz <= DRAWN_CHUNKS; dz++) {
                if (dx * dx + dz * dz > DRAWN_CHUNKS * DRAWN_CHUNKS || dx * lookX + dz * lookZ < 0) continue;
                int x = at.getX() + dx * 16, z = at.getZ() + dz * 16;
                int surface = mc.level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1;
                int y = Mth.clamp(surface, at.getY() - HEIGHT_RANGE, at.getY() + HEIGHT_RANGE);
                BlockPos pos = new BlockPos(x, y, z);
                if (mc.level.isOutsideBuildHeight(pos)) continue;
                seen++;
                if (mc.levelRenderer.isSectionCompiled(pos)) built++;
            }
        }
        return built >= seen * DRAWN_SHARE;
    }
}
