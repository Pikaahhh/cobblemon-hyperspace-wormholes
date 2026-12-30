package dev.hyperspacewormholes.wormholes.world;

import java.io.*;
import net.minecraft.nbt.CompoundTag;

record BlockTemplate(int sx, int sy, int sz, int originX, int originY, int originZ, byte[] cells) {
    static final byte AIR = 0;

    static BlockTemplate load(String name) {
        String path = "crater_formations/" + name;
        CompoundTag data = TemplateTiles.readData(path);
        int[] size = data.getIntArray("size");
        int[] origin = data.getIntArray("origin");
        byte[] cells = new byte[size[0] * size[1] * size[2]];
        TemplateTiles.readTiles(path, data, (x, y, z, state) -> cells[(x * size[1] + y) * size[2] + z] = (byte) (state + 1));
        return new BlockTemplate(size[0], size[1], size[2], origin[0], origin[1], origin[2], cells);
    }

    byte getCell(int column, int y) {
        return cells[(column / sz * sy + y) * sz + column % sz];
    }

    boolean isFilled(int column) {
        for (int y = 0; y < sy; y++) {
            if (getCell(column, y) != AIR) return true;
        }
        return false;
    }

    int getReach() {
        return Math.max(Math.max(originX, sx - 1 - originX), Math.max(originZ, sz - 1 - originZ)) + 1;
    }
}
