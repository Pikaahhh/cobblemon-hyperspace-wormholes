package dev.hyperspacewormholes.wormholes.world;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.zip.GZIPInputStream;

/** Reads the zones' blocks from vanilla structure templates. */
final class TemplateTiles {
    static final int SIDE = 48;
    private static final String ROOT = "/data/hyperspace_wormholes/";

    interface Blocks {
        void at(int x, int y, int z, int state);
    }

    record Columns(String[] palette, int[] start, short[] runs) {}

    private TemplateTiles() {}

    static CompoundTag data(String folder, String name) throws IOException {
        String path = ROOT + folder + "/" + name + ".dat";
        try (InputStream raw = TemplateTiles.class.getResourceAsStream(path)) {
            if (raw == null) throw new IOException("missing " + path);
            return NbtIo.readCompressed(raw, NbtAccounter.unlimitedHeap());
        }
    }

    static String tile(String folder, String name, CompoundTag data, int i) {
        int[] tiles = data.getIntArray("tiles");
        return folder + "/" + name + (data.getBoolean("whole") ? "" : "/" + tiles[i] + "_" + tiles[i + 1] + "_" + tiles[i + 2]);
    }

    static String[] read(String folder, String name, CompoundTag data, Blocks blocks) throws IOException {
        int[] tiles = data.getIntArray("tiles"), shift = data.getIntArray("shift");
        String[] palette = null;
        byte[][] buffer = {new byte[1 << 16]};
        for (int i = 0; i < tiles.length; i += 3) {
            String path = ROOT + "structure/" + tile(folder, name, data, i) + ".nbt";
            String[] own = readTile(path, buffer, tiles[i] * SIDE - shift[0], tiles[i + 1] * SIDE, tiles[i + 2] * SIDE - shift[1],
                    blocks);
            if (palette != null && !Arrays.equals(own, palette)) throw new IOException("palette differs in " + path);
            palette = own;
        }
        if (palette == null) throw new IOException("no tiles for " + name);
        return palette;
    }

    static Columns columns(String folder, String name, CompoundTag data) throws IOException {
        int[] size = data.getIntArray("size");
        int sx = size[0], sz = size[2], height = data.getInt("height"), bottom = data.getInt("bottom");
        short[] cells = new short[sx * sz * height];
        String[] palette = read(folder, name, data, (x, y, z, state) -> cells[(x * sz + z) * height + y] = (short) (state + 1));
        int[] unsorted = data.getIntArray("unsorted");
        int[] start = new int[sx * sz + 1];
        short[] runs = new short[1 << 16];
        int used = 0, next = 0;
        for (int column = 0; column < sx * sz; column++) {
            start[column] = used;
            if (used + 3 * height > runs.length) runs = Arrays.copyOf(runs, Math.max(runs.length * 2, used + 3 * height));
            if (next < unsorted.length && unsorted[next] == column) {
                int count = unsorted[next + 1] * 3;
                for (int i = 0; i < count; i++) runs[used++] = (short) unsorted[next + 2 + i];
                next += 2 + count;
                continue;
            }
            int base = column * height;
            int y = 0;
            while (y < height) {
                short cell = cells[base + y];
                int top = y + 1;
                while (top < height && cells[base + top] == cell) top++;
                if (cell != 0) {
                    runs[used++] = (short) (y + bottom);
                    runs[used++] = (short) (top - y);
                    runs[used++] = (short) (cell - 1);
                }
                y = top;
            }
        }
        start[sx * sz] = used;
        return new Columns(palette, start, Arrays.copyOf(runs, used));
    }

    private static String[] readTile(String path, byte[][] buffer, int ox, int oy, int oz, Blocks blocks) throws IOException {
        ByteBuffer in = unzip(path, buffer);
        if (in.get() != Tag.TAG_COMPOUND) throw new IOException("not a template: " + path);
        skipText(in);
        String[] palette = null;
        for (int type = in.get(); type != Tag.TAG_END; type = in.get()) {
            String key = readText(in);
            if (key.equals("palette")) {
                palette = readPalette(in);
            } else if (key.equals("blocks")) {
                in.get();
                for (int left = in.getInt(); left > 0; left--) readBlock(in, ox, oy, oz, blocks);
            } else {
                skip(in, type);
            }
        }
        if (palette == null) throw new IOException("no palette in " + path);
        return palette;
    }

    private static ByteBuffer unzip(String path, byte[][] buffer) throws IOException {
        try (InputStream raw = TemplateTiles.class.getResourceAsStream(path)) {
            if (raw == null) throw new IOException("missing " + path);
            InputStream in = new GZIPInputStream(raw);
            int used = 0;
            int count;
            while ((count = in.read(buffer[0], used, buffer[0].length - used)) >= 0) {
                used += count;
                if (used == buffer[0].length) buffer[0] = Arrays.copyOf(buffer[0], buffer[0].length * 2);
            }
            return ByteBuffer.wrap(buffer[0], 0, used);
        }
    }

    private static void readBlock(ByteBuffer in, int ox, int oy, int oz, Blocks blocks) {
        int x = 0, y = 0, z = 0, state = 0;
        for (int type = in.get(); type != Tag.TAG_END; type = in.get()) {
            skipText(in);
            if (type == Tag.TAG_LIST) {
                in.position(in.position() + 5);
                x = in.getInt();
                y = in.getInt();
                z = in.getInt();
            } else if (type == Tag.TAG_INT) {
                state = in.getInt();
            } else {
                skip(in, type);
            }
        }
        blocks.at(ox + x, oy + y, oz + z, state);
    }

    private static String[] readPalette(ByteBuffer in) {
        in.get();
        String[] palette = new String[in.getInt()];
        for (int i = 0; i < palette.length; i++) {
            String id = "";
            StringBuilder properties = new StringBuilder();
            for (int type = in.get(); type != Tag.TAG_END; type = in.get()) {
                String key = readText(in);
                if (key.equals("Name")) {
                    id = readText(in);
                } else if (key.equals("Properties")) {
                    for (int inner = in.get(); inner != Tag.TAG_END; inner = in.get()) {
                        properties.append(properties.isEmpty() ? '[' : ',').append(readText(in)).append('=').append(readText(in));
                    }
                    properties.append(']');
                } else {
                    skip(in, type);
                }
            }
            palette[i] = id + properties;
        }
        return palette;
    }

    private static void skip(ByteBuffer in, int type) {
        switch (type) {
            case Tag.TAG_BYTE -> in.get();
            case Tag.TAG_SHORT -> in.getShort();
            case Tag.TAG_INT, Tag.TAG_FLOAT -> in.getInt();
            case Tag.TAG_LONG, Tag.TAG_DOUBLE -> in.getLong();
            case Tag.TAG_BYTE_ARRAY -> in.position(in.getInt() + in.position());
            case Tag.TAG_STRING -> skipText(in);
            case Tag.TAG_LIST -> {
                int inner = in.get();
                for (int left = in.getInt(); left > 0; left--) skip(in, inner);
            }
            case Tag.TAG_COMPOUND -> {
                for (int inner = in.get(); inner != Tag.TAG_END; inner = in.get()) {
                    skipText(in);
                    skip(in, inner);
                }
            }
            case Tag.TAG_INT_ARRAY -> in.position(in.getInt() * 4 + in.position());
            case Tag.TAG_LONG_ARRAY -> in.position(in.getInt() * 8 + in.position());
            default -> throw new IllegalStateException("bad tag type " + type);
        }
    }

    private static void skipText(ByteBuffer in) {
        in.position((in.getShort() & 0xFFFF) + in.position());
    }

    private static String readText(ByteBuffer in) {
        int length = in.getShort() & 0xFFFF;
        String text = new String(in.array(), in.position(), length, StandardCharsets.UTF_8);
        in.position(in.position() + length);
        return text;
    }
}
