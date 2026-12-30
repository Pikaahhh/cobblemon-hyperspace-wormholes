package dev.hyperspacewormholes.wormholes.world;

import dev.hyperspacewormholes.wormholes.world.CraterLayout.Spot;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.util.RandomSource;
import net.minecraft.util.random.SimpleWeightedRandomList;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

public class UltraCraterFeature extends CellFeature {
    private static final String ZONE = "crater_283";
    private static final int CELL = 56;
    private static final int EMPTY_CHANCE = 10;
    private static final int ATTEMPTS = 6;
    private static final int VENT_CHANCE = 35;
    private static final int CARVE_DEPTH = 6;
    private static final int FOOT_DEPTH = 12;
    private static final int FLAGS = Block.UPDATE_CLIENTS;
    private static final SimpleWeightedRandomList<BlockTemplate> SHAPES = SimpleWeightedRandomList.<BlockTemplate>builder()
            .add(BlockTemplate.load("tower_tall"), 8).add(BlockTemplate.load("tower"), 10).add(BlockTemplate.load("tower_small"), 7)
            .add(BlockTemplate.load("tower_small_b"), 7).add(BlockTemplate.load("vent_mound"), 4)
            .add(BlockTemplate.load("vent_mound_small"), 2).build();
    private static final int SHAPE_REACH = SHAPES.unwrap().stream().mapToInt(shape -> shape.data().getReach()).max().getAsInt() + 1;
    private static final int PLATEAU_REACH = CraterLayout.PLATEAUS.stream().mapToInt(BlockTemplate::getReach).max().getAsInt() + 1;
    private static final Block[] LATTICE = {Blocks.RED_NETHER_BRICKS, Blocks.NETHER_BRICKS, Blocks.RED_TERRACOTTA};
    private static final Material[] MATERIALS = Material.values();
    private static final Map<Long, Cell> CELLS = createCache(512);

    // Same order as the blocks in the crater_formations templates
    private enum Material { EARTH, RIDGE, YELLOW, GROOVE, GREEN, PATH, DIRT, SPIRE, ROOT, GLOW, VENT }

    private record Placement(Spot spot, int y, boolean plainEarth) {
        int getTop(int wx, int wz) {
            int column = spot.getColumn(wx, wz);
            int layer = 0;
            while (layer < spot.template().sy() && spot.template().getCell(column, layer) != BlockTemplate.AIR) layer++;
            if (layer == 0) return Integer.MIN_VALUE;
            return y + layer - 1;
        }
    }

    private record Cell(List<Placement> shapes, List<BlockPos> vents) {}

    @Override
    protected void place(WorldGenLevel level, ChunkPos chunk, Ground ground) {
        CraterLayout layout = CraterLayout.get(ground.seed());
        List<Spot> spots = findNearby(chunk, PLATEAU_REACH, CraterLayout.PLATEAU_CELL, layout::findPlateau);
        spots.addAll(findNearby(chunk, CraterLayout.CRATER_REACH, CraterLayout.CRATER_CELL, layout::getCrater));
        spots.removeIf(spot -> !hasRoom(ground, spot));
        List<Placement> placed = new ArrayList<>();
        for (Spot spot : spots) {
            int y = getCached(layout.heights, spot, () -> getBaseHeight(ground, spot));
            placed.add(new Placement(spot, y, true));
        }

        List<BlockPos> vents = new ArrayList<>();
        CellLookup<Cell> lookup = (cx, cz) ->
                getCached(CELLS, ground.seed() ^ ChunkPos.asLong(cx, cz), () -> createCell(ground, layout, cx, cz));
        for (Cell cell : findNearby(chunk, SHAPE_REACH, CELL, lookup)) {
            placed.addAll(cell.shapes);
            vents.addAll(cell.vents);
        }

        for (int x = chunk.getMinBlockX(); x <= chunk.getMaxBlockX(); x++) {
            for (int z = chunk.getMinBlockZ(); z <= chunk.getMaxBlockZ(); z++) {
                List<Placement> covering = getCovering(placed, x, z);
                if (covering.isEmpty()) finishGround(level, vents, x, z);
                else buildColumn(level, covering, x, z);
            }
        }
    }

    private static List<Placement> getCovering(List<Placement> placed, int x, int z) {
        return placed.stream().filter(placement -> placement.spot.covers(x, z)).toList();
    }

    private static int getSurface(WorldGenLevel level, int x, int z) {
        return ScatteredZones.fitHeight(level, x, z, level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z)) - 1;
    }

    private static void finishGround(WorldGenLevel level, List<BlockPos> vents, int x, int z) {
        BlockPos pos = new BlockPos(x, getSurface(level, x, z), z);
        BlockState existing = level.getBlockState(pos);
        boolean isVent = vents.contains(pos.atY(0)) && !existing.isAir() && existing.getFluidState().isEmpty();
        if (isVent) level.setBlock(pos, SteamVent.BLOCK.get().defaultBlockState(), FLAGS);
        else mixEarth(level, pos);
    }

    private static void buildColumn(WorldGenLevel level, List<Placement> covering, int x, int z) {
        int surface = getSurface(level, x, z);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, surface, z);
        int top = covering.stream().mapToInt(placement -> placement.getTop(x, z)).max().getAsInt();
        if (top >= surface - CARVE_DEPTH) {
            for (int y = top + 1; y <= surface; y++) level.setBlock(pos.setY(y), Blocks.AIR.defaultBlockState(), FLAGS);
        }

        int placedTop = surface;
        for (Placement placement : covering) placedTop = Math.max(placedTop, placeColumn(level, placement, pos));
        // The old surface could've been carved away. The ground's a bit further down then
        pos.setY(placedTop);
        while (pos.getY() > placedTop - CARVE_DEPTH && level.isEmptyBlock(pos)) pos.move(Direction.DOWN);
        mixEarth(level, pos);
    }

    private static int placeColumn(LevelAccessor level, Placement placement, BlockPos.MutableBlockPos pos) {
        int minY = level.getMinBuildHeight() + 1;
        int maxY = level.getMaxBuildHeight() - 1;
        BlockTemplate template = placement.spot.template();
        int column = placement.spot.getColumn(pos.getX(), pos.getZ());
        int placedTop = Integer.MIN_VALUE;
        for (int layer = 0; layer < template.sy(); layer++) {
            byte cell = template.getCell(column, layer);
            int y = placement.y + layer;
            if (cell == BlockTemplate.AIR || y < minY || y > maxY) continue;
            pos.setY(y);
            if (level.getBlockState(pos).is(Blocks.BEDROCK)) continue;

            BlockState state = getBlock(MATERIALS[cell - 1], pos, placement.plainEarth).defaultBlockState();
            level.setBlock(pos, state, FLAGS);
            placedTop = y;
            if (layer == 0) fillBelow(level, pos, state, Math.max(minY, y - FOOT_DEPTH));
        }
        return placedTop;
    }

    private static void fillBelow(LevelAccessor level, BlockPos.MutableBlockPos pos, BlockState state, int lowest) {
        for (int y = pos.getY() - 1; y >= lowest; y--) {
            if (!level.getBlockState(pos.setY(y)).canBeReplaced()) return;
            level.setBlock(pos, state, FLAGS);
        }
    }

    private static void mixEarth(LevelAccessor level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (state.is(Blocks.COARSE_DIRT) || state.is(Blocks.PODZOL)) level.setBlock(pos, getEarth(pos).defaultBlockState(), FLAGS);
    }

    private static Block getEarth(BlockPos pos) {
        boolean isPlain = (mix(hashColumn(pos.getX(), pos.getZ()) ^ 0xD1A7L) & 1) == 0;
        return isPlain ? Blocks.DIRT : Blocks.COARSE_DIRT;
    }

    private static Block getBlock(Material material, BlockPos pos, boolean plainEarth) {
        long h = mix(pos.asLong());
        return switch (material) {
            case EARTH -> plainEarth ? getEarth(pos) : Blocks.BROWN_TERRACOTTA;
            case RIDGE -> Blocks.MUD_BRICKS;
            case YELLOW -> Blocks.YELLOW_TERRACOTTA;
            case GROOVE -> Blocks.TERRACOTTA;
            case GREEN, PATH -> Blocks.MOSS_BLOCK;
            case DIRT -> Blocks.DIRT;
            case SPIRE -> LATTICE[Math.floorMod(h + Math.floorMod(pos.getY(), 4), LATTICE.length)];
            case ROOT -> (h & 3) == 0 ? Blocks.POLISHED_BLACKSTONE : Blocks.BLACKSTONE;
            case GLOW -> Blocks.SHROOMLIGHT;
            case VENT -> SteamVent.BLOCK.get();
        };
    }

    private static Cell createCell(Ground ground, CraterLayout layout, int cx, int cz) {
        RandomSource random = createRandom(ground.seed(), cx, cz, 0x7A11E5L);
        List<Placement> shapes = new ArrayList<>();
        if (random.nextInt(100) >= EMPTY_CHANCE) {
            BlockTemplate template = SHAPES.getRandomValue(random).orElseThrow();
            int margin = template.getReach() + 1;
            int range = Math.max(1, CELL - 2 * margin);
            for (int attempt = 0; attempt < ATTEMPTS && shapes.isEmpty(); attempt++) {
                int x = cx * CELL + margin + random.nextInt(range);
                int z = cz * CELL + margin + random.nextInt(range);
                Spot spot = new Spot(template, 0, x, z, Rotation.getRandom(random), random.nextBoolean());
                if (!spot.isClearOf((wx, wz) -> isTaken(layout, wx, wz)) || !hasRoom(ground, spot)) continue;
                shapes.add(new Placement(spot, getBaseHeight(ground, spot), false));
            }
        }

        if (random.nextInt(100) >= VENT_CHANCE) return new Cell(shapes, List.of());
        int ventX = cx * CELL + 8 + random.nextInt(CELL - 16);
        int ventZ = cz * CELL + 8 + random.nextInt(CELL - 16);
        return new Cell(shapes, isTaken(layout, ventX, ventZ) ? List.of() : List.of(new BlockPos(ventX, 0, ventZ)));
    }

    private static boolean hasRoom(Ground ground, Spot spot) {
        return ScatteredZones.hasRoom(ground.level(), ZONE, spot.x(), spot.z(), spot.template().getReach());
    }

    private static boolean isTaken(CraterLayout layout, int x, int z) {
        return layout.getPlateauDistance(x, z) <= 2 || layout.isOnCrater(x, z);
    }

    private static int getBaseHeight(Ground ground, Spot spot) {
        int x = spot.x();
        int z = spot.z();
        int r = spot.template().getReach() / 2;
        int sum = ground.getHeight(x, z) + ground.getHeight(x + r, z) + ground.getHeight(x - r, z)
                + ground.getHeight(x, z + r) + ground.getHeight(x, z - r);
        return Math.round(sum / 5f) - 1 - spot.template().originY();
    }
}
