package dev.hyperspacewormholes.wormholes.world;

import it.unimi.dsi.fastutil.HashCommon;
import java.util.*;
import java.util.function.Supplier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.*;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.levelgen.feature.*;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import org.jetbrains.annotations.Nullable;

// For shapes bigger than a chunk. The world's split into cells with up to one shape each. Every chunk works out the ones
// that reach it from the seed. That way they all find the same ones
public abstract class CellFeature extends Feature<NoneFeatureConfiguration> {
    public record Ground(ChunkGenerator generator, WorldGenLevel level, RandomState randomState, long seed) {
        public int getHeight(int x, int z) {
            int height = generator.getBaseHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, level, randomState);
            return ScatteredZones.fitHeight(level, x, z, height);
        }

        public int getLowestHeight(int x, int z, int reach) {
            int step = reach / 2;
            int lowest = Integer.MAX_VALUE;
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) lowest = Math.min(lowest, getHeight(x + dx * step, z + dz * step));
            }
            return lowest;
        }
    }

    interface CellLookup<T> {
        @Nullable T find(int cx, int cz);
    }

    protected CellFeature() {
        super(NoneFeatureConfiguration.CODEC);
    }

    protected abstract void place(WorldGenLevel level, ChunkPos chunk, Ground ground);

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        WorldGenLevel level = context.level();
        place(level, new ChunkPos(context.origin()), new Ground(context.chunkGenerator(), level,
                level.getLevel().getChunkSource().randomState(), ScatteredZones.getSeed(level)));
        return true;
    }

    static <T> List<T> findNearby(ChunkPos chunk, int reach, int cellSize, CellLookup<T> lookup) {
        return findInCells(chunk.getMinBlockX() - reach, chunk.getMinBlockZ() - reach,
                chunk.getMaxBlockX() + reach, chunk.getMaxBlockZ() + reach, cellSize, lookup);
    }

    static <T> List<T> findNearby(int x, int z, int cellRadius, int cellSize, CellLookup<T> lookup) {
        int reach = cellRadius * cellSize;
        return findInCells(x - reach, z - reach, x + reach, z + reach, cellSize, lookup);
    }

    private static <T> List<T> findInCells(int x0, int z0, int x1, int z1, int cellSize, CellLookup<T> lookup) {
        List<T> found = new ArrayList<>();
        for (int cx = Math.floorDiv(x0, cellSize); cx <= Math.floorDiv(x1, cellSize); cx++) {
            for (int cz = Math.floorDiv(z0, cellSize); cz <= Math.floorDiv(z1, cellSize); cz++) {
                T here = lookup.find(cx, cz);
                if (here != null) found.add(here);
            }
        }
        return found;
    }

    // The big numbers just scramble the bits. Every feature has its own salt or they'd all roll the same
    static RandomSource createRandom(long seed, int cx, int cz, long salt) {
        return RandomSource.create(seed ^ salt ^ cx * 0x9E3779B97F4A7C15L ^ cz * 0xC2B2AE3D27D4EB4FL);
    }

    static long hashCell(long seed, int cx, int cz, long salt) {
        return mix(seed ^ cx * 0x9E3779B97F4A7C15L ^ cz * 0xC2B2AE3D27D4EB4FL ^ salt);
    }

    static <K, V> Map<K, V> createCache(int limit) {
        return new LinkedHashMap<>(16, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<K, V> eldest) {
                return size() > limit;
            }
        };
    }

    static <K, V> V getCached(Map<K, V> cache, K key, Supplier<V> create) {
        synchronized (cache) {
            if (cache.containsKey(key)) return cache.get(key);
        }
        V value = create.get();
        synchronized (cache) {
            cache.put(key, value);
        }
        return value;
    }

    static long hashColumn(int x, int z) {
        long h = x * 0x9E3779B97F4A7C15L ^ z * 0xC2B2AE3D27D4EB4FL;
        return Math.abs((h ^ h >>> 31) * 0xBF58476D1CE4E5B9L >>> 7);
    }

    static long mix(long h) {
        return HashCommon.murmurHash3(h);
    }

    static double toUnit(long h) {
        return (h >>> 40) / (double) (1L << 24);
    }

    static double roll(long h, int index, int limit) {
        return toUnit(mix(h + index)) * limit;
    }
}
