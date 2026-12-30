package dev.hyperspacewormholes.wormholes.world;

import static dev.hyperspacewormholes.wormholes.world.CellFeature.*;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.*;
import java.util.stream.*;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Rotation;
import org.jetbrains.annotations.Nullable;

public final class CraterLayout {
    static final int PLATEAU_CELL = 576;
    static final int CRATER_CELL = 62;
    private static final int PLATEAU_MARGIN = 160;
    private static final int PLATEAU_CHANCE = 50;
    private static final int SMALL_PLATEAU_CHANCE = 30;
    private static final int EMPTY_CHANCE = 20;
    private static final int CRATER_ATTEMPTS = 3;
    private static final int CRATER_CLEARANCE = 3;
    private static final int PAD = CRATER_CLEARANCE + 2;
    private static final int ZONE_X = 130;
    private static final int ZONE_Z = 113;
    private static final int ZONE_REPEAT = 10_000;
    private static final int ZONE_CLEARANCE = 640;
    private static final int GIANT_RANGE = 300;
    private static final int GIANT_ONE_IN = 3;
    private static final int MAX_GIANTS = 5;

    static final List<BlockTemplate> PLATEAUS = Stream.of("plateau", "plateau_small").map(BlockTemplate::load).toList();
    static final List<BlockTemplate> CRATERS = IntStream.rangeClosed(1, 11).mapToObj(i -> BlockTemplate.load("piece_" + i)).toList();
    static final int CRATER_REACH = CRATERS.stream().mapToInt(BlockTemplate::getReach).max().getAsInt() + 1;
    private static final double[] CRATER_ODDS = createCraterOdds();
    private static final List<float[]> PLATEAU_DISTANCES = PLATEAUS.stream().map(CraterLayout::measureDistances).toList();
    private static final Map<Long, CraterLayout> LAYOUTS = new ConcurrentHashMap<>();

    private final long seed;
    private final Map<Long, Optional<Spot>> craterCache = new ConcurrentHashMap<>();
    final Map<Spot, Integer> heights = createCache(512);

    private CraterLayout(long seed) {
        this.seed = seed;
    }

    static CraterLayout get(long seed) {
        if (LAYOUTS.size() > 16) LAYOUTS.clear();
        return LAYOUTS.computeIfAbsent(seed, CraterLayout::new);
    }

    public record Spot(BlockTemplate template, int kind, int x, int z, Rotation rotation, boolean mirror) {
        int getColumn(int wx, int wz) {
            return getPaddedColumn(wx, wz, 0);
        }

        int getPaddedColumn(int wx, int wz, int pad) {
            BlockPos offset = new BlockPos(wx - x, 0, wz - z).rotate(Zone.getInverse(rotation));
            int tx = template.originX() + pad + (mirror ? -offset.getX() : offset.getX());
            int tz = template.originZ() + pad + offset.getZ();
            int sx = template.sx() + 2 * pad;
            int sz = template.sz() + 2 * pad;
            if (tx < 0 || tz < 0 || tx >= sx || tz >= sz) return -1;
            return tx * sz + tz;
        }

        boolean covers(int wx, int wz) {
            int column = getColumn(wx, wz);
            return column >= 0 && template.isFilled(column);
        }

        boolean isClearOf(BiPredicate<Integer, Integer> taken) {
            int reach = template.getReach();
            for (int wx = x - reach; wx <= x + reach; wx += 2) {
                for (int wz = z - reach; wz <= z + reach; wz += 2) {
                    if (covers(wx, wz) && taken.test(wx, wz)) return false;
                }
            }
            return true;
        }
    }

    // How far every column is from the plateau. Once forwards and once backwards is enough because each column only
    // looks at neighbours that are already done
    private static float[] measureDistances(BlockTemplate template) {
        int sx = template.sx() + 2 * PAD;
        int sz = template.sz() + 2 * PAD;
        float[] distance = new float[sx * sz];
        Arrays.fill(distance, Float.MAX_VALUE);
        for (int x = 0; x < template.sx(); x++) {
            for (int z = 0; z < template.sz(); z++) {
                if (template.isFilled(x * template.sz() + z)) distance[(x + PAD) * sz + z + PAD] = 0;
            }
        }

        for (int step : new int[]{1, -1}) {
            for (int x = step > 0 ? 1 : sx - 2; x > 0 && x < sx - 1; x += step) {
                for (int z = step > 0 ? 1 : sz - 2; z > 0 && z < sz - 1; z += step) {
                    int index = x * sz + z;
                    int beside = index - step * sz;
                    float straight = Math.min(distance[beside], distance[index - step]) + 1;
                    float diagonal = Math.min(distance[beside - 1], distance[beside + 1]) + Mth.SQRT_OF_TWO;
                    distance[index] = Math.min(distance[index], Math.min(straight, diagonal));
                }
            }
        }
        return distance;
    }

    private static double[] createCraterOdds() {
        double[] odds = new double[CRATERS.size()];
        double total = 0;
        for (int i = 0; i < odds.length; i++) {
            BlockTemplate crater = CRATERS.get(i);
            total += 1 / Math.sqrt(IntStream.range(0, crater.sx() * crater.sz()).filter(crater::isFilled).count());
            odds[i] = total;
        }
        for (int i = 0; i < odds.length; i++) odds[i] /= total;
        return odds;
    }

    public static List<Spot> findGiants(long seed, Spot zone) {
        ToDoubleFunction<Spot> distance = crater -> Math.hypot(crater.x() - zone.x(), crater.z() - zone.z());
        return findNearby(zone.x(), zone.z(), GIANT_RANGE / CRATER_CELL + 1, CRATER_CELL, get(seed)::getCrater).stream()
                .filter(crater -> distance.applyAsDouble(crater) <= GIANT_RANGE && hasGiant(seed, crater))
                .sorted(Comparator.comparingDouble(distance)).limit(MAX_GIANTS).toList();
    }

    private static boolean hasGiant(long seed, Spot crater) {
        int cx = Math.floorDiv(crater.x(), CRATER_CELL);
        int cz = Math.floorDiv(crater.z(), CRATER_CELL);
        return toUnit(hashCell(seed, cx, cz, 0x61A47L)) * GIANT_ONE_IN < 1;
    }

    public static Spot getNearestZone(int x, int z) {
        int zoneX = ZONE_X + (int) Math.round((x - ZONE_X) / (double) ZONE_REPEAT) * ZONE_REPEAT;
        int zoneZ = ZONE_Z + (int) Math.round((z - ZONE_Z) / (double) ZONE_REPEAT) * ZONE_REPEAT;
        return new Spot(PLATEAUS.getFirst(), 0, zoneX, zoneZ, Rotation.NONE, false);
    }

    @Nullable Spot findPlateau(int cx, int cz) {
        long h = hashCell(seed, cx, cz, 0x7A11E7L);
        if (roll(h, 1, 100) >= PLATEAU_CHANCE) return null;
        int kind = roll(h, 2, 100) < SMALL_PLATEAU_CHANCE ? 1 : 0;
        int x = cx * PLATEAU_CELL + PLATEAU_MARGIN + (int) roll(h, 3, PLATEAU_CELL - 2 * PLATEAU_MARGIN);
        int z = cz * PLATEAU_CELL + PLATEAU_MARGIN + (int) roll(h, 4, PLATEAU_CELL - 2 * PLATEAU_MARGIN);
        Spot zone = getNearestZone(x, z);
        if (Math.hypot(x - zone.x(), z - zone.z()) < ZONE_CLEARANCE) return null;
        Rotation rotation = Rotation.values()[(int) roll(h, 5, 4)];
        return new Spot(PLATEAUS.get(kind), kind, x, z, rotation, roll(h, 6, 1) < 0.5);
    }

    float getPlateauDistance(int x, int z) {
        List<Spot> plateaus = findNearby(x, z, 1, PLATEAU_CELL, this::findPlateau);
        plateaus.add(getNearestZone(x, z));
        float best = Float.MAX_VALUE;
        for (Spot plateau : plateaus) {
            int column = plateau.getPaddedColumn(x, z, PAD);
            if (column >= 0) best = Math.min(best, PLATEAU_DISTANCES.get(plateau.kind())[column]);
        }
        return best;
    }

    @Nullable Spot getCrater(int cx, int cz) {
        if (craterCache.size() > 100_000) craterCache.clear();
        return craterCache.computeIfAbsent(ChunkPos.asLong(cx, cz), key -> Optional.ofNullable(findCrater(cx, cz))).orElse(null);
    }

    private @Nullable Spot findCrater(int cx, int cz) {
        long cell = hashCell(seed, cx, cz, 0xC4A7E5L);
        if (roll(cell, 1, 100) < EMPTY_CHANCE) return null;
        for (int attempt = 1; attempt <= CRATER_ATTEMPTS; attempt++) {
            long h = mix(cell + 31L * attempt);
            int kind = 0;
            while (kind < CRATER_ODDS.length - 1 && roll(h, 1, 1) > CRATER_ODDS[kind]) kind++;
            int x = cx * CRATER_CELL + (int) roll(h, 2, CRATER_CELL);
            int z = cz * CRATER_CELL + (int) roll(h, 3, CRATER_CELL);
            Rotation rotation = Rotation.values()[(int) roll(h, 4, 4)];
            Spot spot = new Spot(CRATERS.get(kind), kind, x, z, rotation, roll(h, 5, 1) < 0.5);
            if (spot.isClearOf((wx, wz) -> getPlateauDistance(wx, wz) <= CRATER_CLEARANCE)) return spot;
        }
        return null;
    }

    boolean isOnCrater(int x, int z) {
        int cells = Mth.positiveCeilDiv(CRATER_REACH, CRATER_CELL);
        return findNearby(x, z, cells, CRATER_CELL, this::getCrater).stream().anyMatch(crater -> crater.covers(x, z));
    }
}
