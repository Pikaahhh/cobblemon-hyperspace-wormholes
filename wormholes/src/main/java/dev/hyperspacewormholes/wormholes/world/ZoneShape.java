package dev.hyperspacewormholes.wormholes.world;

import java.io.*;
import java.util.*;
import java.util.zip.GZIPInputStream;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

// The blocks are in runs of 3 numbers: how far above the zone's lowest block it starts, how tall it is and which block from
// the palette. columnStarts has where each column's runs begin, columns go x * sz + z
record ZoneShape(int sx, int sz, BlockState[] palette, byte[] walkable, int[] columnStarts, short[] runs, Ground ground,
                 Map<Integer, float[]> edgeDistances) {
    static final ZoneShape EMPTY = new ZoneShape(0, 0, new BlockState[0], new byte[0], new int[1], new short[0], Ground.NONE, Map.of());

    // Pulls the generated ground around a zone to its height, a weight of 255 is all the way
    record Ground(int x0, int z0, int sx, int sz, short[] height, byte[] weight) {
        static final Ground NONE = new Ground(0, 0, 0, 0, new short[0], new byte[0]);

        static Ground load(String name) {
            try (InputStream raw = ZoneShape.class.getResourceAsStream("/data/hyperspace_wormholes/zones/" + name + ".ground")) {
                if (raw == null) return NONE;
                DataInputStream in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(raw)));
                if (!new String(in.readNBytes(4)).equals("HWG1")) throw new IOException("not a ground file: " + name);
                int x0 = in.readInt();
                int z0 = in.readInt();
                int sx = in.readInt();
                int sz = in.readInt();
                short[] height = new short[sx * sz];
                byte[] weight = new byte[sx * sz];
                for (int i = 0; i < sx * sz; i++) {
                    height[i] = in.readShort();
                    weight[i] = in.readByte();
                }
                return new Ground(x0, z0, sx, sz, height, weight);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }

        double getHeight(int i) {
            return height[i] / 16.0;
        }

        double getWeight(int i) {
            return (weight[i] & 0xFF) / 255.0;
        }
    }

    boolean isInside(int gx, int gz) {
        return gx >= 0 && gz >= 0 && gx < sx && gz < sz;
    }

    boolean isFilled(int gx, int gz) {
        return isInside(gx, gz) && columnStarts[gx * sz + gz] < columnStarts[gx * sz + gz + 1];
    }

    boolean isWalkable(int gx, int gz) {
        return isInside(gx, gz) && walkable[gx * sz + gz] != 0;
    }

    int getBottom(int gx, int gz) {
        return runs[columnStarts[gx * sz + gz]];
    }

    int getTop(int gx, int gz) {
        int last = columnStarts[gx * sz + gz + 1] - 3;
        return runs[last] + runs[last + 1];
    }

    BlockState getBlock(int gx, int y, int gz) {
        if (!isFilled(gx, gz)) return Blocks.AIR.defaultBlockState();
        int column = gx * sz + gz;
        for (int run = columnStarts[column]; run < columnStarts[column + 1]; run += 3) {
            if (y >= runs[run] && y < runs[run] + runs[run + 1]) return palette[runs[run + 2]];
        }
        return Blocks.AIR.defaultBlockState();
    }

    float[] getEdgeDistances(int pad) {
        return edgeDistances.computeIfAbsent(pad, this::measureEdgeDistances);
    }

    private float[] measureEdgeDistances(int pad) {
        List<int[]> edge = new ArrayList<>();
        for (int gx = 0; gx < sx; gx++) {
            for (int gz = 0; gz < sz; gz++) {
                boolean surrounded = isFilled(gx + 1, gz) && isFilled(gx - 1, gz) && isFilled(gx, gz + 1) && isFilled(gx, gz - 1);
                if (isFilled(gx, gz) && !surrounded) edge.add(new int[]{gx, gz});
            }
        }
        int depth = sz + 2 * pad;
        float[] distance = new float[(sx + 2 * pad) * depth];
        for (int i = 0; i < distance.length; i++) {
            int gx = i / depth - pad;
            int gz = i % depth - pad;
            if (isFilled(gx, gz)) continue;
            int best = Integer.MAX_VALUE;
            for (int[] at : edge) best = Math.min(best, Mth.square(at[0] - gx) + Mth.square(at[1] - gz));
            distance[i] = (float) Math.sqrt(best);
        }
        return distance;
    }
}
