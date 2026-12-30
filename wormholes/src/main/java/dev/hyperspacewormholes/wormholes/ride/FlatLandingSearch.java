package dev.hyperspacewormholes.wormholes.ride;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import org.jetbrains.annotations.Nullable;

final class FlatLandingSearch {
    private static final int AREA_SHIFT = 8192;
    private static final int MAX_SHIFTS = 32;
    private static final int GIVE_UP_TICKS = 10 * 20;
    private static final int WATER_SEARCH_TICKS = 100;
    private static final long SEARCH_NANOS_PER_TICK = 25_000_000L;
    private static final int GRID_STEP = 32;
    private static final int ALONG_RANGE = 4096;
    private static final int ACROSS_RANGE = 2048;
    private static final int FLAT_RADIUS = 3;
    private static final int MAX_HEIGHT_DIFFERENCE = 7;
    private static final int NO_GROUND = Integer.MIN_VALUE;

    private record Candidate(int along, int across) {
        int getDistanceSqr() {
            return along * along + across * across;
        }
    }

    private final ServerLevel level;
    private final WormholeDestinations.Plan plan;
    private final boolean needsWater;
    private final boolean underwater;
    private final List<Candidate> candidates = new ArrayList<>();
    private int nextCandidate;
    private int ticks;
    private int shifts;
    private int alongOffset;
    private @Nullable BlockPos found;
    private @Nullable BlockPos bestFlat;
    private @Nullable BlockPos bestRough;
    private double bestRoughScore = Double.MAX_VALUE;
    private boolean done;

    private FlatLandingSearch(ServerLevel level, WormholeDestinations.Plan plan) {
        this.level = level;
        this.plan = plan;
        this.needsWater = plan.type() == WormholeType.BLUE;
        this.underwater = UltraWarpRules.isUnderwater(level);
        for (int along = -ALONG_RANGE; along <= ALONG_RANGE; along += GRID_STEP) {
            for (int across = -ACROSS_RANGE; across <= ACROSS_RANGE; across += GRID_STEP) {
                candidates.add(new Candidate(along, across));
            }
        }
        candidates.sort(Comparator.comparingInt(Candidate::getDistanceSqr));
    }

    static @Nullable FlatLandingSearch start(MinecraftServer server, WormholeDestinations.Plan plan) {
        ServerLevel level = WormholeDestinations.getLevelOrOverworld(server, plan.dimension());
        if (level.dimensionType().hasCeiling() || UltraZones.isZone(level)) return null;
        return new FlatLandingSearch(level, plan);
    }

    @Nullable BlockPos getResult() {
        return found;
    }

    boolean tick() {
        if (done) return true;
        ticks++;
        long deadline = System.nanoTime() + SEARCH_NANOS_PER_TICK;
        boolean canBeDry = !needsWater || ticks >= WATER_SEARCH_TICKS;
        while (found == null && nextCandidate < candidates.size() && System.nanoTime() < deadline) {
            checkCandidate(candidates.get(nextCandidate));
            nextCandidate++;
            if (found == null && canBeDry) found = bestFlat;
        }

        if (found == null && nextCandidate >= candidates.size()) {
            found = bestFlat;
            if (found == null) shiftArea();
        }
        done = found != null || ticks >= GIVE_UP_TICKS || shifts >= MAX_SHIFTS;
        if (found == null && done) found = bestFlat != null ? bestFlat : bestRough;
        return done;
    }

    private void shiftArea() {
        shifts++;
        int steps = (shifts + 1) / 2;
        alongOffset = shifts % 2 == 1 ? steps * AREA_SHIFT : -steps * AREA_SHIFT;
        nextCandidate = 0;
    }

    private void checkCandidate(Candidate candidate) {
        BlockPos start = new BlockPos(plan.x(), 0, plan.z());
        BlockPos centre = plan.offset(start, candidate.along() + alongOffset, candidate.across());
        if (!level.getWorldBorder().isWithinBounds(centre) || !isGeneratedFlat(centre)) return;
        int ground = getGroundY(centre);
        if (ground == NO_GROUND) return;

        int maxDifference = 0;
        double score = 0;
        for (int along = -FLAT_RADIUS; along <= FLAT_RADIUS; along++) {
            for (int across = -FLAT_RADIUS; across <= FLAT_RADIUS; across++) {
                int y = getGroundY(plan.offset(centre, along, across));
                if (y == NO_GROUND) return;
                int difference = Math.abs(y - ground);
                maxDifference = Math.max(maxDifference, difference);
                score += difference * difference;
            }
        }

        BlockPos feet = centre.atY(ground);
        if (maxDifference <= MAX_HEIGHT_DIFFERENCE) {
            if (needsWater && LandingGround.isNearWater(level, feet)) found = feet;
            else if (bestFlat == null) bestFlat = feet;
        } else if (score < bestRoughScore) {
            bestRoughScore = score;
            bestRough = feet;
        }
    }

    private boolean isGeneratedFlat(BlockPos centre) {
        int ground = getDryHeight(centre);
        if (ground == NO_GROUND) return false;
        for (int along = -FLAT_RADIUS; along <= FLAT_RADIUS; along += 2) {
            for (int across = -FLAT_RADIUS; across <= FLAT_RADIUS; across += 2) {
                int y = getDryHeight(plan.offset(centre, along, across));
                if (y == NO_GROUND || Math.abs(y - ground) > MAX_HEIGHT_DIFFERENCE) return false;
            }
        }
        return true;
    }

    private int getDryHeight(BlockPos column) {
        int ground = LandingGround.getGeneratedHeight(level, Heightmap.Types.OCEAN_FLOOR_WG, column.getX(), column.getZ());
        if (ground <= level.getMinBuildHeight() + 1) return NO_GROUND;
        int surface = LandingGround.getGeneratedHeight(level, Heightmap.Types.WORLD_SURFACE_WG, column.getX(), column.getZ());
        if (underwater || surface <= ground) return ground;
        return NO_GROUND;
    }

    private int getGroundY(BlockPos column) {
        Heightmap.Types type = underwater ? Heightmap.Types.OCEAN_FLOOR : Heightmap.Types.MOTION_BLOCKING_NO_LEAVES;
        int terrainTop = LandingGround.getGeneratedHeight(level, Heightmap.Types.OCEAN_FLOOR_WG, column.getX(), column.getZ());
        for (int y = level.getHeight(type, column.getX(), column.getZ()); y > level.getMinBuildHeight() + 1; y--) {
            BlockPos pos = column.atY(y - 1);
            BlockState below = level.getBlockState(pos);
            // Arriving clears whatever grows on top of the generated ground. Water, lava and anything built stays
            boolean willBeCleared = y - 1 >= terrainTop && !below.is(Blocks.WATER) && !below.is(Blocks.LAVA)
                    && !LandingClearing.isBuilt(level, pos, below);
            if (!below.getFluidState().isEmpty() && !underwater && !willBeCleared) return NO_GROUND;
            if (below.isAir() || willBeCleared || LandingClearing.isVegetation(below)) continue;
            if (below.getCollisionShape(level, pos).isEmpty()) continue;
            if (LandingGround.isHazard(below)) return NO_GROUND;
            return y;
        }
        return NO_GROUND;
    }
}
