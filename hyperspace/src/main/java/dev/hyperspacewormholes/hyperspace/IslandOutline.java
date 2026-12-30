package dev.hyperspacewormholes.hyperspace;

import java.util.*;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import org.jetbrains.annotations.Nullable;

class IslandOutline {
    static final int RADIUS = 52;
    static final int SIZE = RADIUS * 2 + 1;
    private static final int MAX_STEP = 2;
    private static final int MIN_LOOP_POINTS = 8;
    private static final int MIN_LINE_POINTS = 3;
    private static final int Y_OFFSET = 4096;

    final int x0, z0;
    final List<EdgeLine> loops = new ArrayList<>();
    final List<EdgeLine> lines = new ArrayList<>();
    long checkedAt;
    long seenChanges;
    private final int[][] heights = new int[SIZE][SIZE];
    private final int[][] lowestBlocks = new int[SIZE][SIZE];
    private final boolean[][] solid = new boolean[SIZE][SIZE];
    private final float[][] snowHeights = new float[SIZE][SIZE];
    private final int[][][] surfaces = new int[SIZE][SIZE][];

    private IslandOutline(BlockPos centre) {
        x0 = centre.getX() - RADIUS;
        z0 = centre.getZ() - RADIUS;
    }

    static @Nullable IslandOutline scan(ClientLevel level, BlockPos centre) {
        IslandOutline outline = new IslandOutline(centre);
        if (!outline.isLoaded(level)) return null;
        boolean foundBlocks = false;
        for (int x = 0; x < SIZE; x++) {
            for (int z = 0; z < SIZE; z++) {
                outline.scanColumn(level, x, z);
                foundBlocks |= outline.solid[x][z];
            }
        }
        if (foundBlocks) return outline;
        return null;
    }

    void trace() {
        traceShape();
        traceSurfaces();
    }

    float getCentreX() {
        return x0 + RADIUS + 0.5f;
    }

    float getCentreZ() {
        return z0 + RADIUS + 0.5f;
    }

    boolean isSolid(int x, int z) {
        return x >= 0 && z >= 0 && x < SIZE && z < SIZE && solid[x][z];
    }

    boolean isOpen(int x, int z, float y) {
        return x < 0 || z < 0 || x >= SIZE || z >= SIZE || lowestBlocks[x][z] >= y;
    }

    boolean isSameAs(IslandOutline other) {
        return x0 == other.x0 && z0 == other.z0
                && Arrays.deepEquals(solid, other.solid)
                && Arrays.deepEquals(heights, other.heights)
                && Arrays.deepEquals(lowestBlocks, other.lowestBlocks)
                && Arrays.deepEquals(snowHeights, other.snowHeights)
                && Arrays.deepEquals(surfaces, other.surfaces);
    }

    private boolean isLoaded(ClientLevel level) {
        for (int chunkX = x0 >> 4; chunkX <= x0 + SIZE >> 4; chunkX++) {
            for (int chunkZ = z0 >> 4; chunkZ <= z0 + SIZE >> 4; chunkZ++) {
                if (!level.hasChunk(chunkX, chunkZ)) return false;
            }
        }
        return true;
    }

    private void scanColumn(ClientLevel level, int x, int z) {
        int worldX = x0 + x, worldZ = z0 + z;
        int floor = level.getMinBuildHeight();
        int lowest = Integer.MAX_VALUE;
        int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, worldX, worldZ);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        LevelChunk chunk = level.getChunk(worldX >> 4, worldZ >> 4);
        List<Integer> floors = new ArrayList<>();
        boolean solidAbove = false;

        snowHeights[x][z] = getSnowHeight(level.getBlockState(pos.set(worldX, top, worldZ)));
        for (int y = top - 1; y >= floor; y--) {
            if ((y & 15) == 15 && chunk.getSection(chunk.getSectionIndex(y)).hasOnlyAir()) {
                y -= 15; // Skips the whole section, the loop takes off the last one
                solidAbove = false;
                continue;
            }
            BlockState state = level.getBlockState(pos.set(worldX, y, worldZ));
            if (state.is(Blocks.SNOW) && floors.isEmpty()) {
                snowHeights[x][z] = getSnowHeight(state);
                continue;
            }
            boolean solidHere = !state.isAir() && !state.is(BlockTags.LEAVES) && !state.is(BlockTags.LOGS)
                    && !state.getCollisionShape(level, pos).isEmpty();
            if (solidHere && !solidAbove) floors.add(y + 1);
            if (solidHere) lowest = y;
            solidAbove = solidHere;
        }

        surfaces[x][z] = floors.stream().mapToInt(Integer::intValue).toArray();
        lowestBlocks[x][z] = lowest;
        solid[x][z] = !floors.isEmpty();
        heights[x][z] = floors.isEmpty() ? floor : floors.getFirst();
    }

    private static float getSnowHeight(BlockState state) {
        if (state.is(Blocks.SNOW)) return state.getValue(SnowLayerBlock.LAYERS) / 8f;
        return 0;
    }

    private float findSnowHeight(int cornerX, int cornerZ, int y) {
        float highest = 0;
        for (int x = Math.max(cornerX - 1, 0); x <= Math.min(cornerX, SIZE - 1); x++) {
            for (int z = Math.max(cornerZ - 1, 0); z <= Math.min(cornerZ, SIZE - 1); z++) {
                if (heights[x][z] == y) highest = Math.max(highest, snowHeights[x][z]);
            }
        }
        return highest;
    }

    // Marching squares. It looks at 4 columns at a time and links the sides where solid ones meet empty ones. Those are
    // halfway between two columns so the keys have everything doubled
    private void traceShape() {
        EdgeLinks links = new EdgeLinks();
        Map<Long, Integer> pointHeights = new HashMap<>();
        for (int x = -1; x < SIZE; x++) {
            for (int z = -1; z < SIZE; z++) {
                boolean a = isSolid(x, z), b = isSolid(x + 1, z);
                boolean d = isSolid(x, z + 1), c = isSolid(x + 1, z + 1);
                List<Long> sides = new ArrayList<>();
                if (a != b) sides.add(addBoundaryPoint(pointHeights, x, z, x + 1, z));
                if (b != c) sides.add(addBoundaryPoint(pointHeights, x + 1, z, x + 1, z + 1));
                if (d != c) sides.add(addBoundaryPoint(pointHeights, x, z + 1, x + 1, z + 1));
                if (a != d) sides.add(addBoundaryPoint(pointHeights, x, z, x, z + 1));
                if (a && sides.size() == 4) sides.add(1, sides.removeLast());
                for (int i = 0; i < sides.size(); i += 2) links.link(sides.get(i), sides.get(i + 1));
            }
        }

        for (List<Long> path : links.findPaths()) {
            if (path.size() < MIN_LOOP_POINTS) continue;
            List<EdgePoint> points = new ArrayList<>();
            for (long key : path) {
                points.add(new EdgePoint(x0 + (int) (key >> 32) / 2f, pointHeights.get(key), z0 + (int) key / 2f));
            }
            loops.add(EdgeLine.create(this, points, true));
        }
    }

    private long addBoundaryPoint(Map<Long, Integer> pointHeights, int x1, int z1, int x2, int z2) {
        long key = (long) (x1 + x2 + 1) << 32 | z1 + z2 + 1 & 0xFFFFFFFFL;
        pointHeights.put(key, isSolid(x1, z1) ? heights[x1][z1] : heights[x2][z2]);
        return key;
    }

    private void traceSurfaces() {
        EdgeLinks links = new EdgeLinks();
        for (int x = 0; x < SIZE; x++) {
            for (int z = 0; z < SIZE; z++) linkOpenSides(links, x, z);
        }
        links.joinSteps(MAX_STEP);

        for (List<Long> path : links.findPaths()) {
            if (path.size() < MIN_LINE_POINTS) continue;
            List<EdgePoint> points = new ArrayList<>();
            for (long key : path) {
                int x = (int) (key >> 40);
                int z = (int) (key >> 20 & 0xFFFFF);
                int y = (int) (key & 0xFFFFF) - Y_OFFSET;
                points.add(new EdgePoint(x0 + x, y + findSnowHeight(x, z, y), z0 + z));
            }
            lines.add(EdgeLine.create(this, points, links.isLoop(path)));
        }
    }

    private void linkOpenSides(EdgeLinks links, int x, int z) {
        int lowest = Integer.MAX_VALUE;
        for (int y : surfaces[x][z]) {
            if (isOpen(x + 1, z, y) || isOpen(x - 1, z, y) || isOpen(x, z + 1, y) || isOpen(x, z - 1, y)) lowest = y;
        }
        for (int y : surfaces[x][z]) {
            if (lowest < y - MAX_STEP) continue;
            if (isOpen(x + 1, z, y)) links.link(packCorner(x + 1, z, y), packCorner(x + 1, z + 1, y));
            if (isOpen(x - 1, z, y)) links.link(packCorner(x, z, y), packCorner(x, z + 1, y));
            if (isOpen(x, z + 1, y)) links.link(packCorner(x, z + 1, y), packCorner(x + 1, z + 1, y));
            if (isOpen(x, z - 1, y)) links.link(packCorner(x, z, y), packCorner(x + 1, z, y));
        }
    }

    // 20 bits for each, and y goes last because joinSteps sorts by it
    private static long packCorner(int x, int z, int y) {
        return (long) x << 40 | (long) z << 20 | y + Y_OFFSET;
    }
}
