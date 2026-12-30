package dev.hyperspacewormholes.wormholes.world;

import dev.hyperspacewormholes.wormholes.world.CellFeature.Ground;
import java.util.*;
import java.util.stream.IntStream;
import net.minecraft.util.RandomSource;
import net.minecraft.util.random.SimpleWeightedRandomList;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Rotation;
import org.jetbrains.annotations.Nullable;

final class PieceLayer {
    private record Piece(Zone shape, int x, int y, int z, Rotation rotation) {}

    interface PlacementCheck {
        boolean test(Ground ground, int x, int z, int reach);
    }

    private final SimpleWeightedRandomList<Zone> shapes;
    private final int cellSize;
    private final int percentChance;
    private final int reach;
    private final long salt;
    private final PlacementCheck placementCheck;
    private final Map<Long, Piece> pieces = CellFeature.createCache(64);

    // Picks from the zones name + first to name + last. Bigger ones get picked less, a weight of 1 makes them all the same
    PieceLayer(String name, int first, int last, int weight, int percentChance, int minCell, long salt, PlacementCheck placementCheck) {
        List<Zone> zones = IntStream.rangeClosed(first, last).mapToObj(i -> Zone.get(name + i)).toList();
        SimpleWeightedRandomList.Builder<Zone> weighted = SimpleWeightedRandomList.builder();
        for (Zone zone : zones) weighted.add(zone, Math.max(1, weight / zone.getReach()));
        this.shapes = weighted.build();
        this.percentChance = percentChance;
        this.salt = salt;
        this.placementCheck = placementCheck;
        this.reach = zones.stream().mapToInt(Zone::getReach).max().getAsInt() + 2;
        this.cellSize = Math.max(minCell, 2 * reach + 8);
    }

    void place(WorldGenLevel level, ChunkPos chunk, Ground ground) {
        for (Piece piece : CellFeature.findNearby(chunk, reach, cellSize, (cx, cz) -> getPiece(ground, cx, cz))) {
            piece.shape.placeRotated(level, chunk, piece.x, piece.y, piece.z, piece.rotation, false);
        }
    }

    boolean covers(Ground ground, int x, int z, int pad) {
        return CellFeature.findNearby(x, z, 1, cellSize, (cx, cz) -> getPiece(ground, cx, cz)).stream()
                .anyMatch(piece -> piece.shape.getDistance(piece.x, piece.z, piece.rotation, x, z, pad) <= pad);
    }

    boolean coversAny(Ground ground, int x, int z, int reach, int pad) {
        return Arrays.stream(getCheckOffsets(reach)).anyMatch(offset -> covers(ground, x + offset[0], z + offset[1], pad));
    }

    private @Nullable Piece getPiece(Ground ground, int cx, int cz) {
        return CellFeature.getCached(pieces, ground.seed() ^ ChunkPos.asLong(cx, cz), () -> findPiece(ground, cx, cz));
    }

    private @Nullable Piece findPiece(Ground ground, int cx, int cz) {
        RandomSource random = CellFeature.createRandom(ground.seed(), cx, cz, salt);
        if (random.nextInt(100) >= percentChance) return null;
        Zone shape = shapes.getRandomValue(random).orElseThrow();
        int reach = shape.getReach();
        int margin = reach + 2;
        int x = cellSize * cx + margin + random.nextInt(cellSize - 2 * margin);
        int z = cellSize * cz + margin + random.nextInt(cellSize - 2 * margin);
        Rotation rotation = Rotation.getRandom(random);
        if (!placementCheck.test(ground, x, z, reach)) return null;
        return new Piece(shape, x, ground.getLowestHeight(x, z, reach) - 1, z, rotation);
    }

    static int[][] getCheckOffsets(int r) {
        int diagonal = r * 7 / 10;
        return new int[][]{{0, 0}, {-r, 0}, {r, 0}, {0, -r}, {0, r},
                {-diagonal, -diagonal}, {diagonal, -diagonal}, {-diagonal, diagonal}, {diagonal, diagonal}};
    }
}
