package dev.hyperspacewormholes.wormholes.ride;

import com.mojang.datafixers.util.Pair;
import dev.hyperspacewormholes.wormholes.Wormholes;
import dev.hyperspacewormholes.wormholes.entity.WormholeEntity;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.resources.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.*;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

public final class StructureWormholes {
    private static final int SEARCH_CHUNKS = 100;
    private static final int ATTEMPTS_PER_TIER = 4;
    private static final int SKY_DISTANCE = 40;
    private static final int SKY_ABOVE = 24;
    private static final int SKY_BEHIND = 12;
    private static final int VOID_SKY_Y = 90;
    private static final int NO_POCKET = Integer.MIN_VALUE;
    private static final String DUNGEONS_AND_TAVERNS = "nova_structures";

    private static final Set<String> LARGE_DUNGEONS_AND_TAVERNS = Set.of(
            "badlands_miner_outpost", "bunker", "conduit_ruin", "creeping_crypt", "desert_ruins",
            "end_lighthouse", "end_ship", "hamlet", "illager_hideout", "illager_manor", "jungle_ruins", "lone_citadel",
            "nether_keep", "nether_port", "piglin_donjon", "piglin_outstation", "remnant_big_remnant",
            "remnant_big_remnant_2", "remnant_big_remnant_3", "remnant_birch_graveyard", "remnant_bridge_remnant",
            "remnant_graveyard", "remnant_taiga_castle", "ruin_town", "shrine_combat_tier_3", "shrine_combat_tier_4",
            "shrine_combat_tier_5", "stray_fort", "toxic_lair", "trident_trial_monument", "undead_crypt");
    private static final Set<String> MONUMENTS_WITHOUT_LEGENDS = Set.of("distortion_nexus", "distortion_portal", "dyna_tree",
            "frost_carrot", "hall_of_origin", "outskirt_stand", "thalic_pyramid", "turnback_cave");

    record Target(ResourceKey<Level> dimension, BlockPos pos, ResourceLocation structure) {}
    record SkySpot(Vec3 pos, float yaw, Vec3 base) {}
    private record Entry(ServerLevel level, Holder<Structure> structure, ResourceLocation id) {}

    private static List<Entry> catalogue = List.of();
    private static @Nullable MinecraftServer catalogueServer;

    static @Nullable Target findStructure(MinecraftServer server, int rings, int x, int z, long seed) {
        List<Entry> all = getCatalogue(server);
        Random random = new Random(seed);
        for (int tier = Mth.clamp(rings, 0, 3); tier >= 0; tier--) {
            int wanted = tier;
            List<Entry> choices = all.stream().filter(entry -> getTier(entry.id()) == wanted).toList();
            for (int attempt = 0; attempt < ATTEMPTS_PER_TIER && !choices.isEmpty(); attempt++) {
                Entry entry = choices.get(random.nextInt(choices.size()));
                try {
                    ServerLevel level = entry.level();
                    Pair<BlockPos, Holder<Structure>> found = level.getChunkSource().getGenerator().findNearestMapStructure(
                            level, HolderSet.direct(entry.structure()), new BlockPos(x, 64, z), SEARCH_CHUNKS, false);
                    if (found != null) return new Target(level.dimension(), found.getFirst(), entry.id());
                } catch (RuntimeException e) {
                    Wormholes.LOGGER.warn("Couldn't look for {}", entry.id(), e);
                }
            }
        }
        return null;
    }

    // How many rings a Wormhole there has. 0 is for villages, 1 for ordinary structures, 2 for big dungeons and 3 for
    // the ones with legends in them. Anything that's -1 never gets one
    private static int getTier(ResourceLocation id) {
        String namespace = id.getNamespace();
        String path = id.getPath();
        if (path.contains("well")) return -1;
        if (path.contains("village") || namespace.equals("cobblemon")) return 0;
        if (namespace.equals(DUNGEONS_AND_TAVERNS) && path.equals("witch_villa")) return 0;
        return switch (namespace) {
            case "minecraft" -> 1;
            case "legendarymonuments" -> MONUMENTS_WITHOUT_LEGENDS.contains(path) ? 2 : 3;
            case DUNGEONS_AND_TAVERNS -> {
                if (path.startsWith("tavern")) yield 1;
                if (path.equals("end_castle")) yield 3;
                yield LARGE_DUNGEONS_AND_TAVERNS.contains(path) ? 2 : -1;
            }
            default -> -1;
        };
    }

    static String getDisplayName(ResourceLocation structure) {
        String path = structure.getPath();
        List<String> words = new ArrayList<>();
        for (String word : path.substring(path.lastIndexOf('/') + 1).split("_")) {
            if (!word.isEmpty()) words.add(word.substring(0, 1).toUpperCase(Locale.ROOT) + word.substring(1));
        }
        return String.join(" ", words);
    }

    static void onStopped() {
        catalogue = List.of();
        catalogueServer = null;
    }

    private static List<Entry> getCatalogue(MinecraftServer server) {
        if (catalogueServer == server) return catalogue;
        List<Entry> entries = new ArrayList<>();
        for (ServerLevel level : server.getAllLevels()) {
            if (UltraDimensions.isOurs(level)) continue;
            for (Holder<StructureSet> set : level.getChunkSource().getGeneratorState().possibleStructureSets()) {
                for (StructureSet.StructureSelectionEntry choice : set.value().structures()) {
                    Holder<Structure> structure = choice.structure();
                    structure.unwrapKey().ifPresent(key -> entries.add(new Entry(level, structure, key.location())));
                }
            }
        }
        catalogue = entries;
        catalogueServer = server;
        return entries;
    }

    static SkySpot findSkySpot(ServerLevel level, BlockPos structure, RandomSource random) {
        double start = random.nextDouble() * Math.PI * 2;
        for (int attempt = 0; attempt < 16; attempt++) {
            double angle = start + attempt * Math.PI / 4;
            double distance = attempt < 8 ? SKY_DISTANCE : SKY_DISTANCE * 0.6;
            double dirX = Math.cos(angle);
            double dirZ = Math.sin(angle);
            BlockPos rider = structure.offset((int) Math.round(dirX * distance), 0, (int) Math.round(dirZ * distance));
            BlockPos wormhole = rider.offset((int) Math.round(dirX * SKY_BEHIND), 0, (int) Math.round(dirZ * SKY_BEHIND));
            for (BlockPos column : List.of(rider, wormhole, structure)) level.getChunk(column);
            int y;
            if (level.dimensionType().hasCeiling()) y = findPocket(level, rider, wormhole);
            else y = getTopY(level, rider, wormhole, structure);
            if (y != NO_POCKET) return createSkySpot(rider, wormhole, y, (float) (Mth.atan2(dirX, -dirZ) * Mth.RAD_TO_DEG));
        }
        int y = Math.min(level.getMinBuildHeight() + level.getLogicalHeight() + 8, level.getMaxBuildHeight() - 12);
        return createSkySpot(structure.east(SKY_DISTANCE), structure.east(SKY_DISTANCE + SKY_BEHIND), y, 90f);
    }

    private static SkySpot createSkySpot(BlockPos rider, BlockPos wormhole, int y, float yaw) {
        Vec3 base = Vec3.atBottomCenterOf(wormhole.atY(y)).add(0, WormholeExits.EXIT_AIM_HEIGHT - WormholeEntity.SIZE / 2, 0);
        return new SkySpot(Vec3.atBottomCenterOf(rider.atY(y)), yaw, base);
    }

    private static int getTopY(ServerLevel level, BlockPos rider, BlockPos wormhole, BlockPos structure) {
        BlockPos middle = new BlockPos((rider.getX() + structure.getX()) / 2, 0, (rider.getZ() + structure.getZ()) / 2);
        int top = Integer.MIN_VALUE;
        for (BlockPos column : List.of(rider, wormhole, structure, middle)) {
            top = Math.max(top, level.getHeight(Heightmap.Types.MOTION_BLOCKING, column.getX(), column.getZ()));
        }
        if (top <= level.getMinBuildHeight() + 1) return VOID_SKY_Y;
        return Math.min(top + SKY_ABOVE, level.getMaxBuildHeight() - 12);
    }

    private static int findPocket(ServerLevel level, BlockPos rider, BlockPos wormhole) {
        for (int y = LandingGround.getCaveTop(level); y > level.getMinBuildHeight() + 8; y--) {
            if (isColumnOpen(level, rider, y - 1, y + 4) && isColumnOpen(level, wormhole, y - 2, y + 5)) return y;
        }
        return NO_POCKET;
    }

    private static boolean isColumnOpen(ServerLevel level, BlockPos column, int fromY, int toY) {
        return BlockPos.betweenClosedStream(column.atY(fromY), column.atY(toY)).allMatch(pos -> {
            BlockState state = level.getBlockState(pos);
            return state.getCollisionShape(level, pos).isEmpty() && state.getFluidState().isEmpty();
        });
    }
}
