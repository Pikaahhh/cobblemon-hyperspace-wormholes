package dev.hyperspacewormholes.wormholes.world;

import com.google.gson.*;
import dev.hyperspacewormholes.wormholes.*;
import dev.hyperspacewormholes.wormholes.ride.WildPlacement;
import java.io.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import org.jetbrains.annotations.Nullable;

// Puts our game maps at random spots in a datapack's world. Each map has its own biomes there and only shows up in those
public class ScatteredZones extends CellFeature {
    private static final FileToIdConverter FILES = FileToIdConverter.json(Wormholes.MOD_ID + "/scattered_zones");
    private static final int ATTEMPTS = 24;
    private static final int MAX_REACH = 600;
    private static final int MIN_GAP = 320;
    private static final int CLEARANCE = 8;
    private static final int SURFACE_DEPTH = 4;
    private static volatile Map<ResourceKey<Level>, Scatter> worlds = Map.of();

    // The ground gets flattened up to inner blocks from the middle, and less and less until outer
    private record Flattening(double height, double inner, double outer) {
        static final Flattening NONE = new Flattening(0, 0, 0);

        static Flattening parse(JsonObject json) {
            if (!json.has("flatten")) return NONE;
            JsonObject flatten = json.getAsJsonObject("flatten");
            double inner = GsonHelper.getAsDouble(flatten, "inner");
            double outer = GsonHelper.getAsDouble(flatten, "outer");
            if (outer <= inner) throw new IllegalArgumentException("outer needs to be bigger than inner");
            return new Flattening(GsonHelper.getAsDouble(flatten, "height"), inner, outer);
        }
    }

    // raise is how many blocks up the map goes, and carve is how many blocks above it get cleared to air
    private record ZoneType(String zone, Set<ResourceKey<Biome>> biomes, Flattening flattening, int raise, int carve,
                            List<PokemonEntry> pokemon) {
        static ZoneType parse(JsonObject json) {
            String zone = GsonHelper.getAsString(json, "zone");
            if (!Zone.exists(zone)) throw new IllegalArgumentException("there's no zone called " + zone);
            Set<ResourceKey<Biome>> biomes = json.getAsJsonArray("biomes").asList().stream()
                    .map(biome -> ResourceKey.create(Registries.BIOME, ResourceLocation.parse(biome.getAsString())))
                    .collect(Collectors.toSet());
            Map<String, PokemonEntry> pokemon = new LinkedHashMap<>();
            if (json.has("pokemon")) PokemonEntry.readAll(json.getAsJsonArray("pokemon"), pokemon, zone);
            return new ZoneType(zone, biomes, Flattening.parse(json), GsonHelper.getAsInt(json, "raise", 0),
                    GsonHelper.getAsInt(json, "carve", 0), PokemonEntry.filterUsable(pokemon));
        }
    }

    private record Scatter(int spacing, List<ZoneType> types, Map<Long, Optional<Placed>> placed) {
        static Scatter parse(JsonObject json) {
            List<ZoneType> types = json.getAsJsonArray("zones").asList().stream()
                    .map(zone -> ZoneType.parse(zone.getAsJsonObject())).toList();
            int spacing = Math.max(GsonHelper.getAsInt(json, "spacing", 80) * 16, MIN_GAP * 2);
            return new Scatter(spacing, types, new ConcurrentHashMap<>());
        }
    }

    private record Placed(Zone zone, ZoneType type) {
        double getGround(int x, int z, double height) {
            Flattening flat = type.flattening;
            if (flat == Flattening.NONE) {
                Zone original = Zone.get(type.zone);
                return original.blendGround(x - zone.movedX(), z - zone.movedZ(), height - type.raise) + type.raise;
            }
            double weight = (flat.outer() - zone.getDistanceFromCentre(x, z)) / (flat.outer() - flat.inner());
            return Mth.lerp(Blends.smoothstep(Mth.clamp(weight, 0, 1)), height, flat.height());
        }
    }

    public static void load(MinecraftServer server) {
        Map<ResourceKey<Level>, Scatter> loaded = new HashMap<>();
        FILES.listMatchingResources(server.getResourceManager()).forEach((file, resource) -> {
            try (Reader reader = resource.openAsReader()) {
                Scatter scatter = Scatter.parse(JsonParser.parseReader(reader).getAsJsonObject());
                loaded.put(ResourceKey.create(Registries.DIMENSION, FILES.fileToId(file)), scatter);
            } catch (IOException | RuntimeException e) {
                Wormholes.LOGGER.error("Skipping scattered zones {} from {}: {}", file, resource.sourcePackId(), e.getMessage());
            }
        });
        worlds = Map.copyOf(loaded);
    }

    static boolean isUsedIn(WorldGenLevel level) {
        return worlds.containsKey(level.getLevel().dimension());
    }

    // The features remember what they place by seed. Another world with our terrain in it can't share that
    static long getSeed(WorldGenLevel level) {
        if (!isUsedIn(level)) return level.getSeed();
        return mix(level.getSeed() ^ level.getLevel().dimension().location().hashCode());
    }

    static @Nullable Zone getZone(WorldGenLevel level, String name, int x, int z) {
        if (!isUsedIn(level)) return Zone.get(name).getNearest(x, z);
        return findNearby(level, x, z).stream().filter(placed -> placed.type.zone.equals(name)).map(Placed::zone)
                .filter(zone -> zone.overlaps(x, z, 0)).findFirst().orElse(null);
    }

    static boolean hasRoom(WorldGenLevel level, String zone, int x, int z, int reach) {
        if (!isUsedIn(level)) return true;
        Scatter scatter = worlds.get(level.getLevel().dimension());
        ZoneType type = scatter.types.stream().filter(other -> other.zone.equals(zone)).findFirst().orElse(null);
        if (type == null || !isAllIn(level, type, x, z, reach)) return false;
        return findNearby(level, x, z).stream().noneMatch(placed -> placed.zone.overlaps(x, z, reach + CLEARANCE));
    }

    static int fitHeight(WorldGenLevel level, int x, int z, int height) {
        if (!isUsedIn(level)) return height;
        double fitted = height;
        for (Placed placed : findNearby(level, x, z)) fitted = placed.getGround(x, z, fitted);
        return Mth.floor(fitted);
    }

    private static boolean isAllIn(WorldGenLevel level, ZoneType type, int x, int z, int reach) {
        return Arrays.stream(PieceLayer.getCheckOffsets(reach))
                .allMatch(offset -> type.biomes.contains(getBiome(level, x + offset[0], z + offset[1])));
    }

    private static ResourceKey<Biome> getBiome(WorldGenLevel level, int x, int z) {
        return level.getLevel().getUncachedNoiseBiome(QuartPos.fromBlock(x), QuartPos.fromBlock(level.getSeaLevel()),
                QuartPos.fromBlock(z)).unwrapKey().orElseThrow();
    }

    private static List<Placed> findNearby(WorldGenLevel level, int x, int z) {
        Scatter scatter = worlds.get(level.getLevel().dimension());
        ChunkPos chunk = new ChunkPos(new BlockPos(x, 0, z));
        return findNearby(chunk, MAX_REACH, scatter.spacing, (cx, cz) -> getPlaced(level, scatter, cx, cz));
    }

    private static @Nullable Placed getPlaced(WorldGenLevel level, Scatter scatter, int cx, int cz) {
        return scatter.placed.computeIfAbsent(ChunkPos.asLong(cx, cz), cell -> Optional.ofNullable(findSpot(level, scatter, cx, cz)))
                .orElse(null);
    }

    private static @Nullable Placed findSpot(WorldGenLevel level, Scatter scatter, int cx, int cz) {
        RandomSource random = createRandom(getSeed(level), cx, cz, 0x5CA77E2L);
        for (int attempt = 0; attempt < ATTEMPTS; attempt++) {
            int x = cx * scatter.spacing + random.nextInt(scatter.spacing - MIN_GAP);
            int z = cz * scatter.spacing + random.nextInt(scatter.spacing - MIN_GAP);
            ResourceKey<Biome> biome = getBiome(level, x, z);
            for (ZoneType type : scatter.types) {
                if (!type.biomes.contains(biome)) continue;
                Zone zone = Zone.get(type.zone).moveTo(x, type.raise, z);
                if (isAllIn(level, type, x, z, zone.getWidth() / 2)) return new Placed(zone, type);
            }
        }
        return null;
    }

    @Override
    protected void place(WorldGenLevel level, ChunkPos chunk, Ground ground) {
        if (!isUsedIn(level)) return;
        for (Placed placed : findNearby(level, chunk.getMiddleBlockX(), chunk.getMiddleBlockZ())) {
            fitGround(level, chunk, placed);
            Zone zone = placed.zone;
            BlockPos arrival = zone.arrival();
            zone.placeRotated(level, chunk, arrival.getX(), arrival.getY(), arrival.getZ(), Rotation.NONE, true);
            carveAbove(level, chunk, placed);
            if (new ChunkPos(zone.spot()).equals(chunk)) WildPlacement.spawnOnSpot(level, zone, placed.type.pokemon);
        }
    }

    private static void fitGround(WorldGenLevel level, ChunkPos chunk, Placed placed) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        BlockState[] surface = new BlockState[SURFACE_DEPTH];
        for (int x = chunk.getMinBlockX(); x <= chunk.getMaxBlockX(); x++) {
            for (int z = chunk.getMinBlockZ(); z <= chunk.getMaxBlockZ(); z++) {
                int top = level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z) - 1;
                int newTop = Mth.floor(placed.getGround(x, z, top + 1)) - 1;
                if (newTop == top || !placed.type.biomes.contains(getBiome(level, x, z))) continue;
                for (int i = 0; i < SURFACE_DEPTH; i++) surface[i] = level.getBlockState(pos.set(x, top - i, z));
                for (int y = top; y > newTop; y--) level.setBlock(pos.set(x, y, z), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                for (int y = top; y < newTop; y++) level.setBlock(pos.set(x, y, z), surface[SURFACE_DEPTH - 1], Block.UPDATE_CLIENTS);
                for (int i = 0; i < SURFACE_DEPTH; i++) level.setBlock(pos.set(x, newTop - i, z), surface[i], Block.UPDATE_CLIENTS);
            }
        }
    }

    private static void carveAbove(WorldGenLevel level, ChunkPos chunk, Placed placed) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int x = chunk.getMinBlockX(); x <= chunk.getMaxBlockX(); x++) {
            for (int z = chunk.getMinBlockZ(); z <= chunk.getMaxBlockZ(); z++) {
                int top = placed.zone.getColumnTop(x, z);
                if (top == Integer.MIN_VALUE) continue;
                for (int y = top; y < top + placed.type.carve; y++) {
                    level.setBlock(pos.set(x, y, z), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
            }
        }
    }
}
