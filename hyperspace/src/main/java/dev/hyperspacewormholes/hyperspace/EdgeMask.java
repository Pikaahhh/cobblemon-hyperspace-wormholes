package dev.hyperspacewormholes.hyperspace;

import java.util.Arrays;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.util.Mth;

class EdgeMask {
    static final int PIXELS_PER_BLOCK = 4;
    static final int PIXELS = IslandOutline.SIZE * PIXELS_PER_BLOCK;
    private static final float FAR = 4;
    private static final float NO_EDGE_HEIGHT = 4095;

    // 16 bits each. The shader reads the distance from red and green and the height from blue and alpha
    private static final int MAX_VALUE = 65535;
    private static final float DISTANCE_OFFSET = 8, DISTANCE_RANGE = 16;
    private static final float HEIGHT_OFFSET = 2048, HEIGHT_STEPS = 16;

    private static DynamicTexture texture;

    static void fill(IslandOutline outline) {
        float[][] distance = new float[PIXELS][PIXELS];
        float[][] height = new float[PIXELS][PIXELS];
        for (int x = 0; x < PIXELS; x++) {
            Arrays.fill(height[x], NO_EDGE_HEIGHT);
            for (int z = 0; z < PIXELS; z++) {
                distance[x][z] = outline.isSolid(x / PIXELS_PER_BLOCK, z / PIXELS_PER_BLOCK) ? -FAR : FAR;
            }
        }
        for (EdgeLine loop : outline.loops) {
            for (int i = 0; i < loop.getSegmentCount(); i++) {
                addLine(outline, loop.points.get(i), loop.getNext(i), distance, height);
            }
        }

        if (texture == null) texture = new DynamicTexture(PIXELS, PIXELS, false);
        for (int x = 0; x < PIXELS; x++) {
            for (int z = 0; z < PIXELS; z++) {
                int d = Mth.clamp(Math.round((distance[x][z] + DISTANCE_OFFSET) / DISTANCE_RANGE * MAX_VALUE), 0, MAX_VALUE);
                int h = Mth.clamp(Math.round((height[x][z] + HEIGHT_OFFSET) * HEIGHT_STEPS), 0, MAX_VALUE);
                texture.getPixels().setPixelRGBA(x, z, (h & 255) << 24 | h >> 8 << 16 | (d & 255) << 8 | d >> 8);
            }
        }
        texture.upload();
    }

    static DynamicTexture getTexture() { return texture; }

    private static void addLine(IslandOutline outline, EdgePoint p, EdgePoint q, float[][] distance, float[][] height) {
        float lineX = q.x() - p.x(), lineZ = q.z() - p.z();
        float lengthSqr = lineX * lineX + lineZ * lineZ;
        float side = lineZ * p.nx() - lineX * p.nz() < 0 ? -1 : 1;
        int minX = Math.max(0, Mth.floor((Math.min(p.x(), q.x()) - FAR - outline.x0) * PIXELS_PER_BLOCK));
        int maxX = Math.min(PIXELS - 1, Mth.ceil((Math.max(p.x(), q.x()) + FAR - outline.x0) * PIXELS_PER_BLOCK));
        int minZ = Math.max(0, Mth.floor((Math.min(p.z(), q.z()) - FAR - outline.z0) * PIXELS_PER_BLOCK));
        int maxZ = Math.min(PIXELS - 1, Mth.ceil((Math.max(p.z(), q.z()) + FAR - outline.z0) * PIXELS_PER_BLOCK));
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                float worldX = outline.x0 + (x + 0.5f) / PIXELS_PER_BLOCK;
                float worldZ = outline.z0 + (z + 0.5f) / PIXELS_PER_BLOCK;
                float along = 0;
                if (lengthSqr != 0) along = Mth.clamp(((worldX - p.x()) * lineX + (worldZ - p.z()) * lineZ) / lengthSqr, 0f, 1f);
                float dx = worldX - (p.x() + lineX * along);
                float dz = worldZ - (p.z() + lineZ * along);
                float toLine = (float) Math.sqrt(dx * dx + dz * dz);
                if (toLine >= Math.abs(distance[x][z])) continue;
                distance[x][z] = side * (dx * lineZ - dz * lineX) >= 0 ? toLine : -toLine;
                height[x][z] = Math.max(p.y(), q.y());
            }
        }
    }
}
