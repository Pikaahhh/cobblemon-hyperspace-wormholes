package dev.hyperspacewormholes.wormholes.world;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Rotation;
import org.jetbrains.annotations.Nullable;

public class ZoneTreesFeature extends CellFeature {
    private static final int CELL = 256;
    private static final int EDGE = 32;
    private static final int ZONE_CLEARANCE = 400;
    private static final int CANOPY_HEIGHT = 30;
    private static final int MAX_REACH = 110;
    private static final double CHANCE = 0.5;
    private final String zone;
    private final List<String> trees;

    private record Spot(int x, int z, int tree, Rotation rotation, long rank) {}

    public ZoneTreesFeature(String zone, List<String> trees) {
        this.zone = zone;
        this.trees = trees;
    }

    @Override
    protected void place(WorldGenLevel level, ChunkPos chunk, Ground ground) {
        for (Spot spot : findNearby(chunk, MAX_REACH, CELL, (cx, cz) -> findSpot(ground.seed(), cx, cz))) {
            if (isCrowded(ground.seed(), spot)) continue;
            if (!ScatteredZones.hasRoom(level, zone, spot.x, spot.z, Zone.get(trees.get(spot.tree)).getReach())) continue;
            int y = Math.max(ground.generator().getSeaLevel(), ground.getHeight(spot.x, spot.z)) + CANOPY_HEIGHT;
            Zone.get(trees.get(spot.tree)).placeRotated(level, chunk, spot.x, y, spot.z, spot.rotation, false);
        }
    }

    private @Nullable Spot findSpot(long seed, int cx, int cz) {
        long h = hashCell(seed, cx, cz, 0x5A1E);
        if (toUnit(h) >= CHANCE) return null;
        int x = cx * CELL + EDGE + (int) roll(h, 1, CELL - 2 * EDGE);
        int z = cz * CELL + EDGE + (int) roll(h, 2, CELL - 2 * EDGE);
        BlockPos centre = Zone.get(zone).getNearest(x, z).getCentre();
        if (Math.hypot(x - centre.getX(), z - centre.getZ()) < ZONE_CLEARANCE) return null;
        return new Spot(x, z, (int) roll(h, 3, trees.size()), Rotation.values()[(int) roll(h, 4, 4)], mix(h + 5));
    }

    private boolean isCrowded(long seed, Spot spot) {
        List<Spot> nearby = findNearby(spot.x, spot.z, 2, CELL, (cx, cz) -> findSpot(seed, cx, cz));
        return nearby.stream().filter(other -> other.tree == spot.tree && other.rank < spot.rank)
                .anyMatch(other -> Math.hypot(other.x - spot.x, other.z - spot.z) < CELL);
    }
}
