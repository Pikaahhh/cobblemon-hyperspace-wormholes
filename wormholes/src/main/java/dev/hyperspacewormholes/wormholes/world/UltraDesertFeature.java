package dev.hyperspacewormholes.wormholes.world;

import java.util.Arrays;
import net.minecraft.world.level.*;

public class UltraDesertFeature extends CellFeature {
    private static final String ZONE = "desert_284";
    private static final int CLEARANCE = 6;

    private static final class Layers {
        static final PieceLayer PLAZA = new PieceLayer(ZONE + "_rock", 1, 1, 60, 35, 384, 0x91A2A5L,
                UltraDesertFeature::hasRoom);
        static final PieceLayer ROCKS = new PieceLayer(ZONE + "_rock", 2, 41, 60, 55, 56, 0xD0C25L,
                (ground, x, z, reach) -> hasRoom(ground, x, z, reach) && !PLAZA.coversAny(ground, x, z, reach + CLEARANCE, 3));
    }

    @Override
    protected void place(WorldGenLevel level, ChunkPos chunk, Ground ground) {
        Layers.PLAZA.place(level, chunk, ground);
        Layers.ROCKS.place(level, chunk, ground);
    }

    private static boolean hasRoom(Ground ground, int x, int z, int reach) {
        if (!ScatteredZones.hasRoom(ground.level(), ZONE, x, z, reach)) return false;
        if (ScatteredZones.isUsedIn(ground.level())) return true;
        Zone zone = Zone.get(ZONE);
        return Arrays.stream(PieceLayer.getCheckOffsets(reach))
                .noneMatch(offset -> zone.getGroundWeight(x + offset[0], z + offset[1]) > 0.02);
    }
}
