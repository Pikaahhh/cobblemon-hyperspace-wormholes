package dev.hyperspacewormholes.wormholes.ride;

import dev.hyperspacewormholes.wormholes.GameplayConfig;
import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.RandomSupport;
import org.jetbrains.annotations.Nullable;

public final class WarpTunnel {
    public static final int OPENING_TICKS = 141;
    public static final int GAME_TOP_RINGS = 3;
    public static final float TUNNEL_RADIUS = 34f;
    public static final float MAX_OFFSET = 21f;
    public static final float CRUISE_SPEED = 1.6f;
    public static final float BOOST_SPEED = 2.9f;
    public static final float MAX_SPEED = 3.3f;
    public static final double MAX_WARP_DISTANCE = 29_000_000;
    static final float LATERAL_SPREAD = 11f;

    private static final double FIRST_WORMHOLE = 240;
    private static final double SPACING = 210;
    private static final double SPACING_JITTER = 70;
    private static final double RING_CHANCE = 0.5;
    private static final double FREE_RING_EVERY = 15_000;
    private static final double WARP_DISTANCE_SCALE = 2;
    private static final double LIGHT_YEAR_BAND = 500;
    private static final double FIRST_RINGS_AT = 1_000;
    // Percent for zero to three rings, one row per 500 light years after 1,000
    private static final int[][] GAME_RING_ODDS = {
            {78, 20, 2, 0}, {66, 30, 4, 0}, {52, 40, 8, 0}, {33, 50, 16, 1}, {32, 50, 16, 2}, {31, 50, 16, 3},
            {30, 50, 16, 4}, {29, 50, 16, 5}};
    private static final double GOLD_RINGS_PER_GAP = 1.2;
    private static final double GOLD_THIN_FROM_LIGHT_YEARS = 2_000;
    private static final double GOLD_THIN_TO_LIGHT_YEARS = 5_000;
    private static final double GOLD_RINGS_FLOOR = 0.125;
    private static final float GOLD_RING_SPREAD = 16f;
    private static final int BENDS_EARLY_TICKS = 15;
    private static final int BEND_IN_TICKS = 60;

    public record GoldRing(int index, double distance, float x, float y) {
        public static final float RADIUS = 3.2f;
        public static final float TOUCH_RADIUS = 3.8f;
    }

    public record Wormhole(int index, double distance, float x, float y, int rings, WormholeKind type, float scale, boolean rainbow) {
        public Wormhole(int index, double distance, float x, float y, int rings, WormholeType type) {
            this(index, distance, x, y, rings, type, 1f, false);
        }

        public float radius() {
            return 6f * scale;
        }
    }

    // The server and every player have to get the same tunnel
    private static final class SeededRolls {
        private long hash;

        SeededRolls(long seed) {
            hash = RandomSupport.mixStafford13(seed);
        }

        double next() {
            double roll = (hash >>> 11) * 0x1.0p-53;
            hash = RandomSupport.mixStafford13(hash);
            return roll;
        }
    }

    public static Wormhole getWormhole(long seed, int index, boolean gameColours, boolean legendaries) {
        SeededRolls rolls = new SeededRolls(seed ^ (index * 0x9E3779B97F4A7C15L));
        double distance = FIRST_WORMHOLE + index * SPACING + (rolls.next() * 2 - 1) * SPACING_JITTER;
        double angle = rolls.next() * Math.PI * 2;
        double radius = Math.sqrt(rolls.next()) * LATERAL_SPREAD;
        float x = (float) (Math.cos(angle) * radius);
        float y = (float) (Math.sin(angle) * radius);

        // Nothing uses the rolls before and after the type, but every tunnel would change without them
        rolls.next();
        double warpDistance = getWarpDistance(distance);
        WormholeKind type = CustomWormholes.pick(rolls.next(), getLightYears(warpDistance),
                roll -> WormholeType.pick(roll, warpDistance, gameColours, legendaries));
        rolls.next();

        int rings;
        if (gameColours && type != WormholeType.PURPLE) rings = rollGameRings(rolls, getLightYears(warpDistance));
        else rings = rollRings(rolls, warpDistance);
        return new Wormhole(index, distance, x, y, rings, type, 1f, type == WormholeType.GOLD);
    }

    private static int rollRings(SeededRolls rolls, double warpDistance) {
        GameplayConfig config = GameplayConfig.get();
        double none = Math.max(config.getRingWeight(0), 1.0E-6);
        int rings = Math.min(GAME_TOP_RINGS, (int) (warpDistance / FREE_RING_EVERY));
        while (rings < GAME_TOP_RINGS && rolls.next() < RING_CHANCE * config.getRingWeight(rings + 1) / none) rings++;
        return rings;
    }

    private static int rollGameRings(SeededRolls rolls, double lightYears) {
        if (lightYears < FIRST_RINGS_AT) return 0;
        int row = Math.min(GAME_RING_ODDS.length - 1, (int) ((lightYears - FIRST_RINGS_AT) / LIGHT_YEAR_BAND));
        int[] odds = GAME_RING_ODDS[row];
        GameplayConfig config = GameplayConfig.get();
        double total = 0;
        for (int i = 0; i <= GAME_TOP_RINGS; i++) total += odds[i] * config.getRingWeight(i);

        double roll = rolls.next() * total;
        double threshold = odds[0] * config.getRingWeight(0);
        int rings = 0;
        while (total > 0 && rings < GAME_TOP_RINGS && roll >= threshold) {
            rings++;
            threshold += odds[rings] * config.getRingWeight(rings);
        }
        return rings;
    }

    public static double getWarpDistance(double moved) {
        return moved * WARP_DISTANCE_SCALE;
    }

    public static double getLightYears(double warpDistance) {
        return warpDistance / WARP_DISTANCE_SCALE;
    }

    public static int getBand(double lightYears) {
        return Math.min(10, (int) (lightYears / LIGHT_YEAR_BAND));
    }

    private static double getDistance(long seed, int index) {
        if (index < 0) return 0;
        return getWormhole(seed, index, true, true).distance();
    }

    public static @Nullable GoldRing goldRing(long seed, int slot) {
        int next = slot / 2;
        double from = getDistance(seed, next - 1);
        double to = getDistance(seed, next);
        double lightYears = getLightYears(getWarpDistance((from + to) / 2));
        double range = GOLD_THIN_TO_LIGHT_YEARS - GOLD_THIN_FROM_LIGHT_YEARS;
        double thinned = Mth.clamp((lightYears - GOLD_THIN_FROM_LIGHT_YEARS) / range, 0, 1);
        double ringsPerGap = GOLD_RINGS_PER_GAP * (1 - (1 - GOLD_RINGS_FLOOR) * thinned);
        SeededRolls rolls = new SeededRolls(seed ^ 0x60D5L ^ (slot * 0xD1B54A32D192ED03L));
        if (rolls.next() >= ringsPerGap / 2) return null;

        double distance = from + (to - from) * (0.2 + 0.5 * (slot % 2) + 0.25 * rolls.next());
        double angle = rolls.next() * Math.PI * 2;
        double radius = Math.sqrt(rolls.next()) * GOLD_RING_SPREAD;
        return new GoldRing(slot, distance, (float) (Math.cos(angle) * radius), (float) (Math.sin(angle) * radius));
    }

    public static double goldRingPassedAt(long seed, int slot) {
        GoldRing ring = goldRing(seed, slot);
        if (ring != null) return ring.distance();
        double to = getDistance(seed, slot / 2);
        if (slot % 2 == 0) return (getDistance(seed, slot / 2 - 1) + to) / 2;
        return to;
    }

    public static int firstGoldSlotAtOrAfter(double progress) {
        return firstIndexAtOrAfter(progress) * 2;
    }

    public static int firstIndexAtOrAfter(double progress) {
        return Math.max(0, (int) Math.floor((progress - FIRST_WORMHOLE - SPACING_JITTER) / SPACING));
    }

    public static boolean touches(GoldRing ring, float offX, float offY) {
        return isWithin(ring.x() - offX, ring.y() - offY, GoldRing.TOUCH_RADIUS);
    }

    public static boolean touches(Wormhole wormhole, float offX, float offY) {
        return isWithin(wormhole.x() - offX, wormhole.y() - offY, wormhole.radius() * 1.5f);
    }

    private static boolean isWithin(float dx, float dy, float reach) {
        return dx * dx + dy * dy <= reach * reach;
    }

    // Two waves that never line up. That way the tunnel doesn't keep bending the same way
    public static float getBendX(float z, float time) {
        double slow = Math.sin(time * 0.0091) * 0.22;
        double fast = Math.sin(time * 0.0233 + 1.3) * 0.12;
        return getBend(z, time, slow + fast);
    }

    public static float getBendY(float z, float time) {
        double slow = Math.sin(time * 0.0127 + 2.1) * 0.16;
        double fast = Math.sin(time * 0.0301 + 0.4) * 0.08;
        return getBend(z, time, slow + fast);
    }

    private static float getBend(float z, float time, double amount) {
        float x = Mth.clamp((time - OPENING_TICKS + BENDS_EARLY_TICKS) / BEND_IN_TICKS, 0f, 1f);
        return x * x * (3 - 2 * x) * (float) amount * z * z / 200f;
    }
}
