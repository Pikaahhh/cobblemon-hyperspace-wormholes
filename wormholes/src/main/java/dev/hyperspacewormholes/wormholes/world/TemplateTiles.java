package dev.hyperspacewormholes.wormholes.world;

import it.unimi.dsi.fastutil.shorts.ShortArrayList;
import java.io.*;
import java.util.zip.GZIPInputStream;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.util.FastBufferedInputStream;
import net.minecraft.world.level.block.state.BlockState;

final class TemplateTiles {
    static final int TILE_SIZE = 48;

    interface BlockReader {
        void onBlock(int x, int y, int z, int state);
    }

    record Columns(BlockState[] palette, int[] starts, short[] runs) {}

    private static InputStream open(String path) {
        return TemplateTiles.class.getResourceAsStream("/data/hyperspace_wormholes/" + path);
    }

    static boolean exists(String path) {
        return TemplateTiles.class.getResource("/data/hyperspace_wormholes/" + path + ".dat") != null;
    }

    static CompoundTag readData(String path) {
        try (InputStream in = open(path + ".dat")) {
            return NbtIo.readCompressed(in, NbtAccounter.unlimitedHeap());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static String getTilePath(String path, CompoundTag data, int i) {
        int[] tiles = data.getIntArray("tiles");
        if (data.getBoolean("whole")) return path;
        return path + "/" + tiles[i] + "_" + tiles[i + 1] + "_" + tiles[i + 2];
    }

    static ListTag readTiles(String path, CompoundTag data, BlockReader reader) {
        int[] tiles = data.getIntArray("tiles");
        int[] shift = data.getIntArray("shift");
        ListTag palette = new ListTag();
        for (int i = 0; i < tiles.length; i += 3) {
            int x = tiles[i] * TILE_SIZE - shift[0];
            int y = tiles[i + 1] * TILE_SIZE;
            int z = tiles[i + 2] * TILE_SIZE - shift[1];
            InputStream raw = open("structure/" + getTilePath(path, data, i) + ".nbt");
            try (DataInputStream in = new DataInputStream(new FastBufferedInputStream(new GZIPInputStream(raw)))) {
                palette = readTile(in, x, y, z, reader);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        return palette;
    }

    // Zones have too many blocks to load them all as tags. This goes through the file by hand
    private static ListTag readTile(DataInput in, int x, int y, int z, BlockReader reader) throws IOException {
        ListTag palette = new ListTag();
        in.readByte();
        in.readUTF();
        for (byte type = in.readByte(); type != Tag.TAG_END; type = in.readByte()) {
            String key = in.readUTF();
            if (key.equals("palette")) {
                palette = ListTag.TYPE.load(in, NbtAccounter.unlimitedHeap());
            } else if (key.equals("blocks")) {
                in.readByte();
                for (int left = in.readInt(); left > 0; left--) readBlock(in, x, y, z, reader);
            } else {
                TagTypes.getType(type).skip(in, NbtAccounter.unlimitedHeap());
            }
        }
        return palette;
    }

    // Only the position is a list and only the state is an int. No need to read the names
    private static void readBlock(DataInput in, int ox, int oy, int oz, BlockReader reader) throws IOException {
        int x = 0;
        int y = 0;
        int z = 0;
        int state = 0;
        for (byte type = in.readByte(); type != Tag.TAG_END; type = in.readByte()) {
            in.skipBytes(in.readUnsignedShort());
            if (type == Tag.TAG_LIST) {
                in.skipBytes(5);
                x = in.readInt();
                y = in.readInt();
                z = in.readInt();
            } else if (type == Tag.TAG_INT) {
                state = in.readInt();
            } else {
                TagTypes.getType(type).skip(in, NbtAccounter.unlimitedHeap());
            }
        }
        reader.onBlock(ox + x, oy + y, oz + z, state);
    }

    static Columns readColumns(String path, CompoundTag data) {
        int[] size = data.getIntArray("size");
        int[] unsorted = data.getIntArray("unsorted");
        int sz = size[2];
        int count = size[0] * sz;
        int height = data.getInt("height");
        int bottom = data.getInt("bottom");
        short[] cells = new short[count * height];
        ListTag palette = readTiles(path, data, (x, y, z, state) -> cells[(x * sz + z) * height + y] = (short) (state + 1));

        int next = 0;
        int[] start = new int[count + 1];
        ShortArrayList runs = new ShortArrayList();
        for (int column = 0; column < count; column++) {
            // Some columns have runs that overlap and those get saved separately: column, how many, then the runs
            if (next < unsorted.length && unsorted[next] == column) {
                int end = next + 2 + unsorted[next + 1] * 3;
                for (int i = next + 2; i < end; i++) runs.add((short) unsorted[i]);
                next = end;
            } else {
                addRuns(runs, cells, column * height, height, bottom);
            }
            start[column + 1] = runs.size();
        }
        BlockState[] blocks = palette.stream()
                .map(state -> NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), (CompoundTag) state)).toArray(BlockState[]::new);
        return new Columns(blocks, start, runs.toShortArray());
    }

    private static void addRuns(ShortArrayList runs, short[] cells, int start, int height, int bottom) {
        int y = 0;
        while (y < height) {
            short cell = cells[start + y];
            int top = y + 1;
            while (top < height && cells[start + top] == cell) top++;
            if (cell != 0) {
                runs.add((short) (y + bottom));
                runs.add((short) (top - y));
                runs.add((short) (cell - 1));
            }
            y = top;
        }
    }
}
