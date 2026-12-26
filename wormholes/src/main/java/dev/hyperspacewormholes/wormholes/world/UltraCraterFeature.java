package dev.hyperspacewormholes.wormholes.world;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/** Generates the Ultra Crater's plateaus, craters, towers and steam vents. */
public class UltraCraterFeature extends CellFeature {
    private static final String FOLDER = "crater_formations";
    private static final int CELL = 56;
    private static final int EMPTY_CHANCE = 10;
    private static final int ATTEMPTS = 6;
    private static final int VENT_CHANCE = 35;
    private static final int CARVE = 6;
    private static final int FOOT = 12;
    private static final int FLAGS = Block.UPDATE_CLIENTS;

    private static final byte EARTH = 1, RIDGE = 2, YELLOW = 3, GROOVE = 4, GREEN = 5, PATH = 6, DIRT_CELL = 7, SPIRE = 8,
            ROOT = 9, GLOW = 10, VENT = 11;

    private static final List<BlockTemplate> PLATEAUS = CraterLayout.PLATEAUS;
    private static final List<BlockTemplate> SHAPES = load("tower_tall", "tower", "tower_small", "tower_small_b",
            "vent_mound", "vent_mound_small");
    private static final int[] WEIGHTS = {8, 10, 7, 7, 4, 2};
    private static final int PLATEAU_REACH = PLATEAUS.stream().mapToInt(BlockTemplate::reach).max().orElse(0) + 1;
    private static final int REACH = SHAPES.stream().mapToInt(BlockTemplate::reach).max().orElse(0) + 1;

    private static final BlockState PLAIN = Blocks.COARSE_DIRT.defaultBlockState();
    private static final BlockState MOUND = Blocks.BROWN_TERRACOTTA.defaultBlockState();
    private static final BlockState MOUND_DARK = Blocks.MUD_BRICKS.defaultBlockState();
    private static final BlockState SIDE = Blocks.YELLOW_TERRACOTTA.defaultBlockState();
    private static final BlockState SIDE_GROOVE = Blocks.TERRACOTTA.defaultBlockState();
    private static final BlockState MOSS = Blocks.MOSS_BLOCK.defaultBlockState();
    private static final BlockState DIRT = Blocks.DIRT.defaultBlockState();
    private static final BlockState[] LATTICE = {Blocks.RED_NETHER_BRICKS.defaultBlockState(),
            Blocks.NETHER_BRICKS.defaultBlockState(), Blocks.RED_TERRACOTTA.defaultBlockState()};
    private static final BlockState ROOT_BLOCK = Blocks.BLACKSTONE.defaultBlockState();
    private static final BlockState ROOT_SMOOTH = Blocks.POLISHED_BLACKSTONE.defaultBlockState();
    private static final BlockState LIGHT = Blocks.SHROOMLIGHT.defaultBlockState();

    private static final Map<Long, Placement> PLATEAU_CACHE = cache(64);
    private static final Map<Long, Placement> CRATER_CACHE = cache(512);
    private static final Map<Long, Cell> SHAPE_CACHE = cache(512);
    private static final BlockState[] EARTH_MIX = {DIRT, PLAIN};

    private record Placement(BlockTemplate template, int x, int y, int z, int turns, boolean mirror, boolean plainEarth) {
        int column(int wx, int wz) {
            return template.column(wx, wz, x, z, turns, mirror);
        }

        byte at(int column, int y) {
            return template.at(column / template.sz(), y, column % template.sz());
        }

        boolean over(int wx, int wz) {
            int column = column(wx, wz);
            return column >= 0 && template.filled(column);
        }

        boolean touches(int x0, int z0) {
            int r = template.reach() + 1;
            return x0 + 15 >= x - r && x0 <= x + r && z0 + 15 >= z - r && z0 <= z + r;
        }
    }

    private record Cell(@Nullable Placement shape, @Nullable BlockPos vent) {}

    @Override
    public boolean place(WorldGenLevel level, ChunkGenerator chunkGenerator, RandomSource random, BlockPos origin) {
        Ground ground = Ground.of(level, chunkGenerator);
        CraterLayout layout = CraterLayout.of(ground.seed());
        int x0 = (origin.getX() >> 4) << 4, z0 = (origin.getZ() >> 4) << 4;
        List<Placement> here = new ArrayList<>();
        List<BlockPos> vents = new ArrayList<>();
        int big = CraterLayout.BIG_CELL;
        for (int cx = Math.floorDiv(x0 - PLATEAU_REACH, big); cx <= Math.floorDiv(x0 + 15 + PLATEAU_REACH, big); cx++) {
            for (int cz = Math.floorDiv(z0 - PLATEAU_REACH, big); cz <= Math.floorDiv(z0 + 15 + PLATEAU_REACH, big); cz++) {
                Placement plateau = plateau(ground, layout, cx, cz);
                if (plateau != null && plateau.touches(x0, z0)) here.add(plateau);
            }
        }
        int step = CraterLayout.CRATER_CELL, reach = CraterLayout.CRATER_REACH;
        for (int cx = Math.floorDiv(x0 - reach, step); cx <= Math.floorDiv(x0 + 15 + reach, step); cx++) {
            for (int cz = Math.floorDiv(z0 - reach, step); cz <= Math.floorDiv(z0 + 15 + reach, step); cz++) {
                Placement crater = crater(ground, layout, cx, cz);
                if (crater != null && crater.touches(x0, z0)) here.add(crater);
            }
        }
        for (int cx = Math.floorDiv(x0 - REACH, CELL); cx <= Math.floorDiv(x0 + 15 + REACH, CELL); cx++) {
            for (int cz = Math.floorDiv(z0 - REACH, CELL); cz <= Math.floorDiv(z0 + 15 + REACH, CELL); cz++) {
                Cell cell = shapeAndVent(ground, layout, cx, cz);
                Placement shape = cell.shape();
                BlockPos vent = cell.vent();
                if (shape != null && shape.touches(x0, z0)) here.add(shape);
                if (vent != null && vent.getX() >> 4 == x0 >> 4 && vent.getZ() >> 4 == z0 >> 4) vents.add(vent);
            }
        }
        buildSlice(level, here, vents, x0, z0);
        return true;
    }

    private static void buildSlice(LevelAccessor level, List<Placement> here, List<BlockPos> vents, int x0, int z0) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int[] columns = new int[here.size()];
        int minY = level.getMinBuildHeight() + 1, maxY = level.getMaxBuildHeight() - 1;
        for (int wx = x0; wx < x0 + 16; wx++) {
            for (int wz = z0; wz < z0 + 16; wz++) {
                int surface = level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, wx, wz) - 1;
                boolean covered = false;
                int top = Integer.MIN_VALUE;
                for (int i = 0; i < here.size(); i++) {
                    Placement placement = here.get(i);
                    int column = placement.column(wx, wz);
                    columns[i] = column;
                    if (column < 0) continue;
                    int layer = 0;
                    while (layer < placement.template().sy() && placement.at(column, layer) != BlockTemplate.AIR) layer++;
                    if (layer > 0) top = Math.max(top, placement.y() + layer - 1 - placement.template().oy());
                    covered |= layer > 0 || placement.over(wx, wz);
                }
                if (!covered) {
                    plain(level, pos.set(wx, surface, wz), vents);
                    continue;
                }
                int placedTop = surface;
                if (top != Integer.MIN_VALUE && top < surface && surface - top <= CARVE) {
                    for (int y = top + 1; y <= surface; y++) {
                        level.setBlock(pos.set(wx, y, wz), Blocks.AIR.defaultBlockState(), FLAGS);
                    }
                }
                for (int i = 0; i < here.size(); i++) {
                    int column = columns[i];
                    if (column < 0) continue;
                    Placement placement = here.get(i);
                    for (int layer = 0; layer < placement.template().sy(); layer++) {
                        byte cell = placement.at(column, layer);
                        if (cell == BlockTemplate.AIR) continue;
                        int y = placement.y() + layer - placement.template().oy();
                        if (y < minY || y > maxY) continue;
                        if (level.getBlockState(pos.set(wx, y, wz)).is(Blocks.BEDROCK)) continue;
                        BlockState state = block(cell, pos, placement.plainEarth());
                        level.setBlock(pos, state, FLAGS);
                        placedTop = Math.max(placedTop, y);
                        if (layer == 0) {
                            for (int depth = 1; depth <= FOOT && y - depth >= minY; depth++) {
                                BlockState below = level.getBlockState(pos.set(wx, y - depth, wz));
                                if (!below.isAir() && !below.canBeReplaced()) break;
                                level.setBlock(pos, state, FLAGS);
                            }
                        }
                    }
                }
                mixTop(level, pos.set(wx, placedTop, wz), placedTop);
            }
        }
    }

    private static void mixTop(LevelAccessor level, BlockPos.MutableBlockPos pos, int top) {
        for (int y = top; y >= top - CARVE; y--) {
            BlockState state = level.getBlockState(pos.setY(y));
            if (state.isAir()) continue;
            if (state.is(Blocks.COARSE_DIRT) || state.is(Blocks.PODZOL)) level.setBlock(pos, earth(pos), FLAGS);
            return;
        }
    }

    private static BlockState earth(BlockPos pos) {
        return EARTH_MIX[(int) Math.floorMod(mix(hash(pos.getX(), pos.getZ()) ^ 0xD1A7L), (long) EARTH_MIX.length)];
    }

    private static void plain(LevelAccessor level, BlockPos.MutableBlockPos pos, List<BlockPos> vents) {
        BlockState existing = level.getBlockState(pos);
        for (BlockPos vent : vents) {
            if (vent.getX() == pos.getX() && vent.getZ() == pos.getZ() && !existing.isAir() && existing.getFluidState().isEmpty()) {
                level.setBlock(pos, SteamVent.BLOCK.get().defaultBlockState(), FLAGS);
                return;
            }
        }
        if (existing.is(Blocks.PODZOL) || existing.is(Blocks.COARSE_DIRT)) level.setBlock(pos, earth(pos), FLAGS);
    }

    private static BlockState block(byte cell, BlockPos pos, boolean plainEarth) {
        long h = mix(pos.asLong());
        return switch (cell) {
            case EARTH -> plainEarth ? earth(pos) : MOUND;
            case RIDGE -> MOUND_DARK;
            case YELLOW -> SIDE;
            case GROOVE -> SIDE_GROOVE;
            case GREEN, PATH -> MOSS;
            case DIRT_CELL -> DIRT;
            case SPIRE -> LATTICE[(int) Math.floorMod(h + Math.floorMod(pos.getY(), 4), (long) LATTICE.length)];
            case ROOT -> (h & 3) == 0 ? ROOT_SMOOTH : ROOT_BLOCK;
            case GLOW -> LIGHT;
            case VENT -> SteamVent.BLOCK.get().defaultBlockState();
            default -> MOUND;
        };
    }

    private static @Nullable Placement plateau(Ground ground, CraterLayout layout, int cx, int cz) {
        return cachedPlacement(PLATEAU_CACHE, ground, layout.seed(), cx, cz, layout.plateau(cx, cz));
    }

    private static @Nullable Placement crater(Ground ground, CraterLayout layout, int cx, int cz) {
        return cachedPlacement(CRATER_CACHE, ground, layout.seed(), cx, cz, layout.crater(cx, cz));
    }

    private static @Nullable Placement cachedPlacement(Map<Long, Placement> cache, Ground ground, long seed, int cx, int cz,
                                                       @Nullable CraterLayout.Spot spot) {
        long key = seed ^ ChunkPos.asLong(cx, cz);
        synchronized (cache) {
            if (cache.containsKey(key)) return cache.get(key);
        }
        Placement placement = null;
        if (spot != null) {
            BlockTemplate template = spot.template();
            int y = baseHeight(ground, spot.x(), spot.z(), template.reach());
            placement = new Placement(template, spot.x(), y, spot.z(), spot.turns(), spot.mirror(), true);
        }
        synchronized (cache) {
            cache.put(key, placement);
        }
        return placement;
    }

    private static Cell shapeAndVent(Ground ground, CraterLayout layout, int cx, int cz) {
        long key = layout.seed() ^ ChunkPos.asLong(cx, cz);
        synchronized (SHAPE_CACHE) {
            Cell known = SHAPE_CACHE.get(key);
            if (known != null) return known;
        }
        RandomSource random = random(layout.seed(), cx, cz, 0x7A11E5L);
        Placement shape = null;
        if (random.nextInt(100) >= EMPTY_CHANCE) {
            BlockTemplate template = SHAPES.get(pick(random));
            int margin = template.reach() + 1, range = Math.max(1, CELL - 2 * margin);
            for (int attempt = 0; attempt < ATTEMPTS && shape == null; attempt++) {
                int x = cx * CELL + margin + random.nextInt(range);
                int z = cz * CELL + margin + random.nextInt(range);
                Placement attempted = new Placement(template, x, 0, z, random.nextInt(4), random.nextBoolean(), false);
                if (isClear(layout, attempted)) {
                    int y = baseHeight(ground, x, z, template.reach());
                    shape = new Placement(template, x, y, z, attempted.turns(), attempted.mirror(), false);
                }
            }
        }
        BlockPos vent = null;
        if (random.nextInt(100) < VENT_CHANCE) {
            int vx = cx * CELL + 8 + random.nextInt(CELL - 16), vz = cz * CELL + 8 + random.nextInt(CELL - 16);
            if (layout.plateauDistance(vx, vz) > 2 && !layout.onCrater(vx, vz)) vent = new BlockPos(vx, 0, vz);
        }
        Cell cell = new Cell(shape, vent);
        synchronized (SHAPE_CACHE) {
            SHAPE_CACHE.put(key, cell);
        }
        return cell;
    }

    private static boolean isClear(CraterLayout layout, Placement placement) {
        int r = placement.template().reach();
        for (int wx = placement.x() - r; wx <= placement.x() + r; wx += 2) {
            for (int wz = placement.z() - r; wz <= placement.z() + r; wz += 2) {
                if (!placement.over(wx, wz)) continue;
                if (layout.plateauDistance(wx, wz) <= 2 || layout.onCrater(wx, wz)) return false;
            }
        }
        return true;
    }

    private static int pick(RandomSource random) {
        int total = 0;
        for (int weight : WEIGHTS) total += weight;
        int roll = random.nextInt(total);
        for (int i = 0; i < WEIGHTS.length; i++) {
            roll -= WEIGHTS[i];
            if (roll < 0) return i;
        }
        return 0;
    }

    private static int baseHeight(Ground ground, int x, int z, int reach) {
        int r = reach / 2;
        int sum = ground.at(x, z) + ground.at(x + r, z) + ground.at(x - r, z) + ground.at(x, z + r) + ground.at(x, z - r);
        return Math.round(sum / 5f) - 1;
    }

    private static List<BlockTemplate> load(String... names) {
        return Stream.of(names).map(n -> BlockTemplate.load(FOLDER, n)).toList();
    }
}
