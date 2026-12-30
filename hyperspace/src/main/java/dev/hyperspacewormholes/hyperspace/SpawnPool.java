package dev.hyperspacewormholes.hyperspace;

import java.util.*;
import java.util.function.Predicate;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import org.jetbrains.annotations.Nullable;

// What can spawn on a trip. It's complete if nothing that fits was left out, and only then do the weights from the data
// files change how often each one spawns
public record SpawnPool(List<Bucket> buckets, boolean isComplete) {
    private static List<SpawnEntry> entries = List.of();
    private static final Map<String, SpawnPool> cache = new HashMap<>();
    private static int reloadCount;

    // Everything goes in a bucket by its base stat total
    enum Band {
        COMMON(3, 0, 340, 60, 1),
        UNCOMMON(2, 341, 460, 28, 1.2),
        RARE(2, 461, 540, 10, 1.35),
        ULTRA_RARE(1, 541, Integer.MAX_VALUE, 2, 1.5);

        private final int bucketSize;
        private final int minStats;
        private final int maxStats;
        private final float weight;
        private final double rarityGrowth;

        Band(int bucketSize, int minStats, int maxStats, float weight, double rarityGrowth) {
            this.bucketSize = bucketSize;
            this.minStats = minStats;
            this.maxStats = maxStats;
            this.weight = weight;
            this.rarityGrowth = rarityGrowth;
        }

        private int getDistance(SpawnEntry entry) {
            return Math.max(0, Math.max(minStats - entry.getBst(), entry.getBst() - maxStats));
        }

        private float getWeight(int rarity) {
            return weight * (float) Math.pow(rarityGrowth, rarity);
        }
    }

    record Bucket(Band band, List<SpawnEntry> entries) {
        private boolean isFull() {
            return entries.size() >= band.bucketSize;
        }

        private boolean isRare() {
            return band == Band.RARE || band == Band.ULTRA_RARE;
        }

        private Bucket filterFor(ServerPlayer player) {
            return new Bucket(band, entries.stream().filter(entry -> entry.pokemonEntry().isAllowedFor(player)).toList());
        }

        private double getAverageWeight() {
            return entries.stream().mapToDouble(entry -> entry.pokemonEntry().weight()).average().orElse(1);
        }
    }

    static void load() {
        entries = SpawnEntry.readTag("hyperspace");
        cache.clear();
        reloadCount++;
    }

    static int getReloadCount() {
        return reloadCount;
    }

    static SpawnPool get(WorldData.Trip trip) {
        if (cache.size() > 64) cache.clear();
        List<String> types = trip.getTypesOrGhost();
        return cache.computeIfAbsent(SpawnTiers.getTier(trip.stars) + " " + types + " " + trip.poolSeed, key -> {
            List<Bucket> buckets = rollBuckets(trip.stars, types, trip.poolSeed);
            List<SpawnEntry> leftOut = findCandidates(entry -> entry.hasType(types)
                    && SpawnTiers.fits(entry.species(), SpawnTiers.getTier(trip.stars)), buckets);
            return new SpawnPool(buckets, leftOut.isEmpty());
        });
    }

    static List<Bucket> rollBuckets(int stars, List<String> types, long seed) {
        RandomSource random = RandomSource.create(seed);
        List<Bucket> buckets = Arrays.stream(Band.values()).map(band -> new Bucket(band, new ArrayList<>())).toList();
        int tier = SpawnTiers.getTier(stars);
        Predicate<SpawnEntry> fitsType = entry -> entry.hasType(types);
        Predicate<SpawnEntry> fitsTier = entry -> SpawnTiers.fits(entry.species(), tier);
        Predicate<SpawnEntry> isGrownUp = entry -> !SpawnTiers.isBaby(entry.species());
        fillBuckets(buckets, findCandidates(fitsType.and(fitsTier), buckets), random);
        if (hasGaps(buckets)) fillBuckets(buckets, findCandidates(fitsType.and(isGrownUp), buckets), random);
        if (hasGaps(buckets)) fillBuckets(buckets, findCandidates(fitsTier, buckets), random);
        return buckets;
    }

    // The same seed needs the same order to pick the same Pokemon
    private static List<SpawnEntry> findCandidates(Predicate<SpawnEntry> test, List<Bucket> buckets) {
        return new ArrayList<>(entries.stream()
                .filter(entry -> entry.species().getBehaviour().getMoving().getWalk().getCanWalk() && test.test(entry))
                .filter(entry -> buckets.stream().noneMatch(bucket -> bucket.entries.contains(entry)))
                .sorted(Comparator.comparing((SpawnEntry entry) -> entry.species().getName()).thenComparing(SpawnEntry::words)).toList());
    }

    private static boolean hasGaps(List<Bucket> buckets) {
        return buckets.stream().anyMatch(bucket -> !bucket.isFull());
    }

    private static void fillBuckets(List<Bucket> buckets, List<SpawnEntry> left, RandomSource random) {
        for (Bucket bucket : buckets) {
            List<SpawnEntry> matching = new ArrayList<>(left.stream().filter(entry -> bucket.band.getDistance(entry) == 0).toList());
            while (!bucket.isFull() && !matching.isEmpty()) {
                SpawnEntry chosen = SpawnEntry.pickWeighted(matching, random);
                matching.remove(chosen);
                left.remove(chosen);
                bucket.entries.add(chosen);
            }
        }

        for (Bucket bucket : buckets.reversed()) {
            while (!bucket.isFull() && !left.isEmpty()) {
                SpawnEntry closest = Collections.min(left, Comparator.comparingInt(bucket.band::getDistance));
                left.remove(closest);
                bucket.entries.add(closest);
            }
        }
    }

    SpawnPool filterFor(ServerPlayer player) {
        return new SpawnPool(buckets.stream().map(bucket -> bucket.filterFor(player)).toList(), isComplete);
    }

    boolean isRare(SpawnEntry entry) {
        return buckets.stream().anyMatch(bucket -> bucket.isRare() && bucket.entries.contains(entry));
    }

    @Nullable SpawnEntry pick(int rarity, RandomSource random) {
        float[] chances = getBucketChances(rarity);
        float roll = random.nextFloat();
        int rolled = 0;
        while (rolled < buckets.size() - 1 && roll >= chances[rolled]) {
            roll -= chances[rolled];
            rolled++;
        }
        int found = findFilledBucket(rolled);
        if (found < 0) return null;
        List<SpawnEntry> pool = buckets.get(found).entries;
        if (isComplete) return SpawnEntry.pickWeighted(pool, random);
        return pool.get(random.nextInt(pool.size()));
    }

    float[] getBucketChances(int rarity) {
        float[] weights = new float[buckets.size()];
        float total = 0;
        for (int i = 0; i < weights.length; i++) {
            weights[i] = buckets.get(i).band.getWeight(rarity);
            total += weights[i];
        }

        float[] chances = new float[buckets.size()];
        for (int i = 0; i < chances.length; i++) {
            int target = findFilledBucket(i);
            if (target >= 0) chances[target] += weights[i] / total;
        }
        if (isComplete) applyEntryWeights(chances);
        return chances;
    }

    // Buckets with heavier entries come up more often, but all the chances together stay the same
    private void applyEntryWeights(float[] chances) {
        float totalBefore = 0;
        float totalAfter = 0;
        for (int i = 0; i < chances.length; i++) {
            totalBefore += chances[i];
            chances[i] *= (float) buckets.get(i).getAverageWeight();
            totalAfter += chances[i];
        }
        if (totalAfter <= 0) return;
        for (int i = 0; i < chances.length; i++) chances[i] *= totalBefore / totalAfter;
    }

    private int findFilledBucket(int start) {
        for (int i = start; i >= 0; i--) {
            if (!buckets.get(i).entries.isEmpty()) return i;
        }
        for (int i = start + 1; i < buckets.size(); i++) {
            if (!buckets.get(i).entries.isEmpty()) return i;
        }
        return -1;
    }
}
