package dev.hyperspacewormholes.wormholes.ride;

import com.cobblemon.mod.common.api.pokemon.PokemonProperties;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import dev.hyperspacewormholes.wormholes.Wormholes;
import dev.hyperspacewormholes.wormholes.world.*;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.util.*;
import net.minecraft.util.random.SimpleWeightedRandomList;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.*;

// The still Xurkitree all over the Ultra Plant. One per cell at most and giant ones push out the small ones
final class PlantStatues {
    static final String SCENERY_TAG = "hyperspace_wormholes.plant_scenery";
    private static final int SPAWN_RANGE = 192;
    private static final int MAX_CACHED_SPOTS = 50_000;
    private static final int MIN_GAP = 3;
    private static final float STATUE_HEIGHT = 5.96f * 0.9f;
    // How far a statue reaches to each side for every block of height, and 72 is the tallest one
    private static final float FOOTPRINT = 0.44f;
    private static final double GIANT_REACH = 72 * FOOTPRINT + 1;

    private static final SimpleWeightedRandomList<Integer> SMALL_HEIGHTS = SimpleWeightedRandomList.<Integer>builder()
            .add(13, 30).add(19, 30).add(21, 15).add(31, 10).add(35, 10).build();
    private static final SimpleWeightedRandomList<Integer> GIANT_HEIGHTS = SimpleWeightedRandomList.<Integer>builder()
            .add(45, 3).add(55, 3).add(64, 2).add(72, 2).build();
    private static final Layer SMALL_STATUES = new Layer(56, 60, 8, SMALL_HEIGHTS, 0x5EA1A27L, 0);
    private static final Layer GIANT_STATUES = new Layer(144, 70, 24, GIANT_HEIGHTS, 0x61A27E5L, 1);
    private static final Spot NO_STATUE = new Spot(0, 0, 0, 0, 0, 0);

    private static final class Layer {
        final int cellSize;
        final int chancePercent;
        final int margin;
        final SimpleWeightedRandomList<Integer> heights;
        final long salt;
        final int rank;
        final Map<Long, Spot> cachedSpots = new HashMap<>();

        Layer(int cellSize, int chancePercent, int margin, SimpleWeightedRandomList<Integer> heights, long salt, int rank) {
            this.cellSize = cellSize;
            this.chancePercent = chancePercent;
            this.margin = margin;
            this.heights = heights;
            this.salt = salt;
            this.rank = rank;
        }

        List<Spot> getSpotsAround(CellFeature.Ground ground, int x, int z, double range) {
            List<Spot> spots = new ArrayList<>();
            int minX = Math.floorDiv((int) (x - range), cellSize), maxX = Math.floorDiv((int) (x + range), cellSize);
            int minZ = Math.floorDiv((int) (z - range), cellSize), maxZ = Math.floorDiv((int) (z + range), cellSize);
            for (int cx = minX; cx <= maxX; cx++) {
                for (int cz = minZ; cz <= maxZ; cz++) {
                    int cellX = cx, cellZ = cz;
                    Spot spot = cachedSpots.computeIfAbsent(ChunkPos.asLong(cx, cz), key -> rollSpot(ground, cellX, cellZ));
                    if (spot != NO_STATUE) spots.add(spot);
                }
            }
            return spots;
        }

        private Spot rollSpot(CellFeature.Ground ground, int cx, int cz) {
            RandomSource random = RandomSource.create(ground.seed() ^ cx * 0x9E3779B97F4A7C15L ^ cz * 0xC2B2AE3D27D4EB4FL ^ salt);
            if (random.nextInt(100) >= chancePercent) return NO_STATUE;
            int x = cx * cellSize + margin + random.nextInt(cellSize - 2 * margin);
            int z = cz * cellSize + margin + random.nextInt(cellSize - 2 * margin);
            int height = heights.getRandomValue(random).orElseThrow();

            int reach = Mth.ceil(height * FOOTPRINT) + 2;
            BlockPos middle = new BlockPos(x, 0, z);
            for (BlockPos pos : List.of(middle, middle.west(reach), middle.east(reach), middle.north(reach), middle.south(reach))) {
                if (UltraPlantFeature.isOccupied(ground, pos.getX(), pos.getZ())) return NO_STATUE;
            }
            return new Spot(x, z, height, Mth.wrapDegrees(random.nextFloat() * 360f), rank, ChunkPos.asLong(cx, cz));
        }
    }

    private record Spot(int x, int z, int height, float yaw, int rank, long cellKey) {
        double getReach() {
            return height * FOOTPRINT + 1;
        }

        boolean beats(Spot other) {
            if (rank != other.rank) return rank > other.rank;
            if (height != other.height) return height > other.height;
            return cellKey < other.cellKey;
        }

        boolean crowds(Spot other) {
            return other != this && Math.hypot(x - other.x, z - other.z) < getReach() + other.getReach() + MIN_GAP;
        }
    }

    static void clearCache() {
        SMALL_STATUES.cachedSpots.clear();
        GIANT_STATUES.cachedSpots.clear();
    }

    static void spawnMissing(MinecraftServer server, ServerLevel level) {
        int range = Math.max(SPAWN_RANGE, server.getPlayerList().getViewDistance() * 16);
        CellFeature.Ground ground = new CellFeature.Ground(level.getChunkSource().getGenerator(), level,
                level.getChunkSource().randomState(), level.getSeed());
        for (Layer layer : List.of(SMALL_STATUES, GIANT_STATUES)) {
            if (layer.cachedSpots.size() > MAX_CACHED_SPOTS) layer.cachedSpots.clear();
            Set<Spot> spots = new LinkedHashSet<>();
            for (ServerPlayer player : level.players()) {
                spots.addAll(layer.getSpotsAround(ground, player.getBlockX(), player.getBlockZ(), range));
            }
            for (Spot spot : spots) {
                if (hasRoom(spot, ground)) spawnStatue(level, spot);
            }
        }
    }

    private static boolean hasRoom(Spot spot, CellFeature.Ground ground) {
        if (isCrowded(spot, GIANT_STATUES, ground, spot.getReach() + GIANT_REACH + MIN_GAP)) return false;
        if (spot.rank() == GIANT_STATUES.rank) return true;
        return !isCrowded(spot, SMALL_STATUES, ground, 2 * spot.getReach() + MIN_GAP);
    }

    private static boolean isCrowded(Spot spot, Layer layer, CellFeature.Ground ground, double range) {
        return layer.getSpotsAround(ground, spot.x(), spot.z(), range).stream()
                .anyMatch(other -> spot.crowds(other) && other.beats(spot));
    }

    private static void spawnStatue(ServerLevel level, Spot spot) {
        if (!StaticPokemon.needsScenery(level, spot.x(), spot.z(), 3, SCENERY_TAG)) return;
        try {
            PokemonEntity entity = PokemonProperties.Companion.parse("xurkitree shiny=false").createEntity(level);
            entity.getPokemon().setScaleModifier(spot.height() / STATUE_HEIGHT);
            StaticPokemon.swapAspects(entity, Set.of(), Set.of(PlantXurkitrees.STATUE));
            entity.refreshDimensions();
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, spot.x(), spot.z());
            StaticPokemon.standAt(entity, new Vec3(spot.x() + 0.5, y, spot.z() + 0.5), spot.yaw());
            entity.setNoAi(true);
            entity.setDespawner(PlantXurkitrees.NEVER_DESPAWN);
            StaticPokemon.spawnScenery(entity, SCENERY_TAG, spot.yaw());
        } catch (RuntimeException e) {
            Wormholes.LOGGER.error("Couldn't stand a Xurkitree in the Ultra Plant", e);
        }
    }

    static boolean strike(ServerLevel level, Vec3 around, double range) {
        List<PokemonEntity> statues = level.getEntitiesOfClass(PokemonEntity.class, new AABB(around, around).inflate(range),
                pokemon -> pokemon.getTags().contains(SCENERY_TAG));
        if (statues.isEmpty()) return false;
        PokemonEntity statue = statues.get(level.getRandom().nextInt(statues.size()));
        Vec3 head = statue.position().add(0, statue.getBbHeight() * 0.86, 0);
        level.addFreshEntity(UltraPlantLightning.createBolt(level, head));
        return true;
    }
}
