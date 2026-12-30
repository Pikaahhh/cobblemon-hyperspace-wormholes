package dev.hyperspacewormholes.wormholes.world;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

public class ZoneRocksFeature extends CellFeature {
    private static final int CELL = 18;
    private static final int MAX_REACH = 24;
    private static final int ATTEMPTS = 6;
    private static final int PIT_STEP = 2;
    private static final int PIT_WIDTH = 22;
    private static final int SURFACE_DEPTH = 4;
    private static final int SCAN_FROM_Y = 76;
    private final String zone;
    private final List<String> rocks;
    private final Map<Long, Optional<Rock>> rockCache = new ConcurrentHashMap<>();

    private record Rock(Zone shape, int x, int z, int ground, Rotation rotation, int margin) {}

    public ZoneRocksFeature(String zone, List<String> rocks) {
        this.zone = zone;
        this.rocks = rocks;
    }

    @Override
    protected void place(WorldGenLevel level, ChunkPos chunk, Ground ground) {
        if (rockCache.size() > 100_000) rockCache.clear();
        List<Rock> nearby = findNearby(chunk, MAX_REACH + PIT_WIDTH, CELL, (cx, cz) -> getRock(ground, cx, cz));
        nearby.removeIf(rock -> {
            int distance = Math.max(Math.abs(rock.x - chunk.getMiddleBlockX()), Math.abs(rock.z - chunk.getMiddleBlockZ()));
            return distance > rock.shape.getReach() + PIT_WIDTH + 8;
        });
        // All the pits first or they'd cut into the rocks next to them
        for (Rock rock : nearby) digPit(level, chunk, rock);
        for (Rock rock : nearby) rock.shape.placeRotated(level, chunk, rock.x, rock.ground, rock.z, rock.rotation, true);
    }

    private @Nullable Rock getRock(Ground ground, int cx, int cz) {
        return rockCache.computeIfAbsent(hashCell(ground.seed(), cx, cz, 0x20C4),
                cell -> Optional.ofNullable(findRock(ground, cx, cz, cell))).orElse(null);
    }

    private @Nullable Rock findRock(Ground ground, int cx, int cz, long cell) {
        for (int attempt = 0; attempt < ATTEMPTS; attempt++) {
            long h = attempt == 0 ? cell : mix(cell + 97L * attempt);
            int x = cx * CELL + (int) roll(h, 1, CELL);
            int z = cz * CELL + (int) roll(h, 2, CELL);
            Zone shape = Zone.get(rocks.get((int) roll(h, 3, rocks.size())));
            Zone home = ScatteredZones.getZone(ground.level(), zone, x, z);
            Rotation rotation = Rotation.values()[(int) roll(h, 4, 4)];
            int reach = shape.getReach();
            if (home != null && home.overlaps(x, z, reach) && !shape.isClearOf(home, x, z, rotation)) continue;
            if (!ScatteredZones.hasRoom(ground.level(), zone, x, z, reach + PIT_WIDTH)) continue;

            int r = reach / 2;
            int lowest = ground.getHeight(x, z);
            lowest = Math.min(lowest, Math.min(ground.getHeight(x + r, z), ground.getHeight(x - r, z)));
            lowest = Math.min(lowest, Math.min(ground.getHeight(x, z + r), ground.getHeight(x, z - r)));
            return new Rock(shape, x, z, lowest - 2, rotation, 2 + (int) roll(h, 5, 2));
        }
        return null;
    }

    private static void digPit(WorldGenLevel level, ChunkPos chunk, Rock rock) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        BlockState[] surface = new BlockState[SURFACE_DEPTH];
        for (int x = chunk.getMinBlockX(); x <= chunk.getMaxBlockX(); x++) {
            for (int z = chunk.getMinBlockZ(); z <= chunk.getMaxBlockZ(); z++) {
                float distance = rock.shape.getDistance(rock.x, rock.z, rock.rotation, x, z, PIT_WIDTH);
                if (distance > PIT_WIDTH) continue;
                int floor = rock.ground + Math.max(0, Mth.ceil((distance - rock.margin) / PIT_STEP));
                int top = SCAN_FROM_Y;
                while (top > floor && level.isEmptyBlock(pos.set(x, top, z))) top--;
                if (top <= floor) continue;
                for (int i = 0; i < SURFACE_DEPTH; i++) surface[i] = level.getBlockState(pos.set(x, top - i, z));
                for (int y = top; y > floor; y--) level.setBlock(pos.set(x, y, z), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                for (int i = 0; i < SURFACE_DEPTH; i++) level.setBlock(pos.set(x, floor - i, z), surface[i], Block.UPDATE_CLIENTS);
            }
        }
    }
}
