package dev.hyperspacewormholes.wormholes.world;

import net.minecraft.world.level.*;

public class UltraPlantFeature extends CellFeature {
    private static final String ZONE = "plant_282";
    private static final int FOOT_SPREAD = 3;
    private static final int CLEARANCE = 4;
    private static final int ZONE_CLEARANCE = 16;

    private static final class Layers {
        static final PieceLayer CORE = new PieceLayer(ZONE + "_tower", 1, 3, 1, 80, 160, 0x7011E25L,
                UltraPlantFeature::hasRoom);
        static final PieceLayer OUTER = new PieceLayer(ZONE + "_outer", 1, 14, 1, 30, 96, 0x0B7E25L,
                (ground, x, z, reach) -> hasRoom(ground, x, z, reach) && !CORE.coversAny(ground, x, z, reach + CLEARANCE, FOOT_SPREAD));
    }

    @Override
    protected void place(WorldGenLevel level, ChunkPos chunk, Ground ground) {
        Layers.CORE.place(level, chunk, ground);
        Layers.OUTER.place(level, chunk, ground);
    }

    public static boolean isOccupied(Ground ground, int x, int z) {
        return !hasRoom(ground, x, z, 0) || Layers.CORE.covers(ground, x, z, FOOT_SPREAD) || Layers.OUTER.covers(ground, x, z, FOOT_SPREAD);
    }

    private static boolean hasRoom(Ground ground, int x, int z, int reach) {
        if (ScatteredZones.isUsedIn(ground.level())) return ScatteredZones.hasRoom(ground.level(), ZONE, x, z, reach);
        return !Zone.get(ZONE).getNearest(x, z).overlaps(x, z, reach + ZONE_CLEARANCE);
    }
}
