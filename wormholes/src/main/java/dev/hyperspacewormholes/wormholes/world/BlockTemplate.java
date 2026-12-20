package dev.hyperspacewormholes.wormholes.world;

import net.minecraft.nbt.CompoundTag;

import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;

/**
 * A game model as a grid of blocks, one byte a cell, indexed (x * sy + y) * sz + z. 0 is air and the rest are a
 * palette index plus 1. It's stored as a vanilla structure template, with the size and origin in
 * &lt;name&gt;.dat.
 */
record BlockTemplate(int sx, int sy, int sz, int ox, int oy, int oz, byte[] cells) {
    static final byte AIR = 0;

    static BlockTemplate load(String folder, String name) {
        long began = System.nanoTime();
        try {
            CompoundTag data = TemplateTiles.data(folder, name);
            int[] size = data.getIntArray("size"), origin = data.getIntArray("origin");
            int sx = size[0], sy = size[1], sz = size[2];
            byte[] cells = new byte[sx * sy * sz];
            TemplateTiles.read(folder, name, data, (x, y, z, state) -> cells[(x * sy + y) * sz + z] = (byte) (state + 1));
            BlockTemplate template = new BlockTemplate(sx, sy, sz, origin[0], origin[1], origin[2], cells);
            ZoneCheck.log("formation", name, began, template::write);
            return template;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private void write(DataOutputStream out) throws IOException {
        for (int v : new int[]{sx, sy, sz, ox, oy, oz}) out.writeInt(v);
        out.write(cells);
    }

    byte at(int x, int y, int z) {
        if (x < 0 || y < 0 || z < 0 || x >= sx || y >= sy || z >= sz) return AIR;
        return cells[(x * sy + y) * sz + z];
    }

    boolean filled(int column) {
        for (int y = 0; y < sy; y++) {
            if (at(column / sz, y, column % sz) != AIR) return true;
        }
        return false;
    }

    int reach() {
        return Math.max(Math.max(ox, sx - 1 - ox), Math.max(oz, sz - 1 - oz)) + 1;
    }

    /** The column (x * sz + z) that world column wx, wz falls in, or -1 outside it. turns is in quarter turns. */
    static int local(int wx, int wz, int x, int z, int turns, boolean mirror, int ox, int oz, int sx, int sz) {
        int dx = wx - x, dz = wz - z;
        for (int i = 0; i < turns; i++) {
            int r = dz;
            dz = -dx;
            dx = r;
        }
        if (mirror) dx = -dx;
        int tx = ox + dx, tz = oz + dz;
        if (tx < 0 || tz < 0 || tx >= sx || tz >= sz) return -1;
        return tx * sz + tz;
    }

    int column(int wx, int wz, int x, int z, int turns, boolean mirror) {
        return local(wx, wz, x, z, turns, mirror, ox, oz, sx, sz);
    }
}
