package dev.hyperspacewormholes.hyperspace;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

/** Builds the Hyperspace islands by copying the terrain around the portal. */
public class Zones {
    public static final int BASE = 1000;
    public static final int SLOTS = 64;
    public static final int SPACING = 300;
    public static final int ROW_Z = 20000;

    private static final int QUIET = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;
    private static final int REACH = 48;
    private static final int CLEAR = 55;
    private static final int DEEP = 20;
    private static final int OVERHANG = 3;
    private static final int PIT = 2;
    private static final int DENSE_REACH = 2;
    private static final int DENSE_DEPTH = 4;
    private static final double DENSE_SHARE = 0.75;
    private static final int COVER_REACH = 4;
    private static final int COVER_NEEDED = 20;
    private static final int CEILING = 3;
    private static final int PORTAL_TRIES = 16;
    private static final double PORTAL_INSET = 5;
    private static final double ARRIVAL_GAP = 3;
    private static final double UNEVEN_ARRIVAL = 50;
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    private static final Set<String> SKIPPED_MODS = Set.of("chunkloaders", "rctmod", "waystones", "toms_storage",
            "storagedrawers", "travelersbackpack", "lootr");
    private static final Set<String> SKIPPED_BLOCKS = Set.of("minecraft:nether_portal", "minecraft:end_portal",
            "minecraft:end_gateway", "minecraft:fire", "minecraft:soul_fire", "minecraft:respawn_anchor",
            "cobblemon:healing_machine", "cobblemon:pc", "cobblemon:pc_top");

    private static Map<Integer, Zone> zones = new HashMap<>();
    private static int lastSlot = -1;

    public static class Zone {
        double ax, ay, az;
        float yaw;
        double rx, ry, rz, nx, nz;
        double cy;
        long made;
        List<String> types = new ArrayList<>();

        CompoundTag save() {
            CompoundTag tag = new CompoundTag();
            tag.putDouble("ax", ax);
            tag.putDouble("ay", ay);
            tag.putDouble("az", az);
            tag.putFloat("yaw", yaw);
            tag.putDouble("rx", rx);
            tag.putDouble("ry", ry);
            tag.putDouble("rz", rz);
            tag.putDouble("nx", nx);
            tag.putDouble("nz", nz);
            tag.putDouble("cy", cy);
            tag.putLong("made", made);
            ListTag list = new ListTag();
            for (String type : types) list.add(StringTag.valueOf(type));
            tag.put("types", list);
            return tag;
        }

        static Zone load(CompoundTag tag) {
            Zone zone = new Zone();
            zone.ax = tag.getDouble("ax");
            zone.ay = tag.getDouble("ay");
            zone.az = tag.getDouble("az");
            zone.yaw = tag.getFloat("yaw");
            zone.rx = tag.getDouble("rx");
            zone.ry = tag.getDouble("ry");
            zone.rz = tag.getDouble("rz");
            zone.nx = tag.getDouble("nx");
            zone.nz = tag.getDouble("nz");
            zone.cy = tag.contains("cy") ? tag.getDouble("cy") : zone.ay;
            zone.made = tag.getLong("made");
            ListTag list = tag.getList("types", Tag.TAG_STRING);
            for (int i = 0; i < list.size(); i++) zone.types.add(list.getString(i));
            return zone;
        }
    }

    public static void register() {
        ServerLifecycleEvents.SERVER_STARTING.register(Zones::wipe);
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            WorldData data = WorldData.get(server);
            data.zones.clear();
            data.tasks.keySet().removeIf(island -> island >= BASE);
            data.setDirty();
            zones = data.zones;
        });
    }

    private static void wipe(MinecraftServer server) {
        ResourceLocation id = Hyperspace.HYPERSPACE.location();
        Path dimension = server.getWorldPath(LevelResource.ROOT).resolve("dimensions")
                .resolve(id.getNamespace()).resolve(id.getPath());
        int from = Math.floorDiv(ROW_Z - SPACING / 2, 512);
        int to = Math.floorDiv(ROW_Z + SPACING / 2, 512);
        for (String folder : List.of("region", "entities", "poi")) {
            try (Stream<Path> files = Files.list(dimension.resolve(folder))) {
                for (Path file : files.toList()) {
                    String[] parts = file.getFileName().toString().split("\\.");
                    if (parts.length != 4 || !parts[0].equals("r") || !parts[3].equals("mca")) continue;
                    int z = Integer.parseInt(parts[2]);
                    if (z >= from && z <= to) Files.delete(file);
                }
            } catch (NoSuchFileException ignored) {
            } catch (IOException | NumberFormatException e) {
                Hyperspace.LOGGER.error("Couldn't wipe the Hyperspace zones in {}", folder, e);
            }
        }
    }

    public static boolean isZone(int island) {
        return island >= BASE && zones.containsKey(island - BASE);
    }

    public static Zone get(int island) {
        return zones.get(island - BASE);
    }

    public static int islandAt(BlockPos pos) {
        int slot = Math.floorDiv(pos.getX() + SPACING / 2, SPACING);
        if (slot < 0 || slot >= SLOTS || Math.abs(pos.getZ() - ROW_Z) > SPACING / 2) return -1;
        return BASE + slot;
    }

    public static boolean leftover(BlockPos pos, long born) {
        int island = islandAt(pos);
        if (island < 0) return false;
        Zone zone = get(island);
        return zone == null || born < zone.made;
    }

    public static BlockPos centre(int slot) {
        return new BlockPos(slot * SPACING, 64, ROW_Z);
    }

    public static BlockPos middle(int island) {
        BlockPos centre = centre(island - BASE);
        return new BlockPos(centre.getX(), (int) Math.round(get(island).cy), centre.getZ());
    }

    private static int standingHeight(ServerLevel level, int x, int z) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z), z);
        while (pos.getY() > level.getMinBuildHeight()) {
            pos.move(0, -1, 0);
            BlockState state = level.getBlockState(pos);
            if (state.isAir() || state.is(BlockTags.LEAVES) || state.is(BlockTags.LOGS)) continue;
            if (state.getCollisionShape(level, pos).isEmpty()) continue;
            return pos.getY() + 1;
        }
        return Integer.MIN_VALUE;
    }

    private static void edgePortal(ServerLevel level, BlockPos centre, int slot, Zone zone) {
        int middle = standingHeight(level, centre.getX(), centre.getZ());
        zone.cy = middle == Integer.MIN_VALUE ? zone.ay : middle;
        double bestScore = Double.MAX_VALUE;
        double bestAngle = 0;
        for (int i = 0; i < PORTAL_TRIES; i++) {
            double angle = (i + slot * 0.37) * Math.PI * 2 / PORTAL_TRIES;
            double radius = edge(slot, angle) - PORTAL_INSET;
            double x = centre.getX() + Math.round(Math.cos(angle) * radius) + 0.5;
            double z = centre.getZ() + Math.round(Math.sin(angle) * radius) + 0.5;
            int y = standingHeight(level, (int) Math.floor(x), (int) Math.floor(z));
            if (y == Integer.MIN_VALUE) continue;
            int arrivalY = standingHeight(level, (int) Math.floor(x - Math.cos(angle) * ARRIVAL_GAP),
                    (int) Math.floor(z - Math.sin(angle) * ARRIVAL_GAP));
            double score = Math.abs(y - zone.cy) + (arrivalY == y ? 0 : UNEVEN_ARRIVAL);
            if (score >= bestScore) continue;
            bestScore = score;
            bestAngle = angle;
            zone.rx = x;
            zone.ry = y;
            zone.rz = z;
        }
        if (bestScore == Double.MAX_VALUE) return;
        zone.nx = -Math.cos(bestAngle);
        zone.nz = -Math.sin(bestAngle);
        clearAbove(level, BlockPos.containing(zone.rx, zone.ry, zone.rz));
        zone.ax = zone.rx + zone.nx * ARRIVAL_GAP;
        zone.az = zone.rz + zone.nz * ARRIVAL_GAP;
        zone.ay = zone.ry;
        clearAbove(level, BlockPos.containing(zone.ax, zone.ay, zone.az));
        zone.yaw = (float) Math.toDegrees(Math.atan2(-zone.nx, zone.nz));
    }

    public static void release(ServerLevel level, int island) {
        int slot = island - BASE;
        if (!zones.containsKey(slot)) return;
        BlockPos centre = centre(slot);
        AABB area = new AABB(centre).inflate(CLEAR, level.getHeight(), CLEAR);
        for (Entity entity : level.getEntities((Entity) null, area, entity -> !(entity instanceof Player))) entity.discard();
        clear(level, centre);
        zones.remove(slot);
        WorldData.get(level.getServer()).setDirty();
    }

    private static void clearAbove(ServerLevel level, BlockPos base) {
        for (BlockPos pos : BlockPos.betweenClosed(base.offset(-1, 0, -1), base.offset(1, 3, 1))) {
            if (!level.getBlockState(pos).isAir()) level.setBlock(pos, AIR, QUIET);
        }
    }

    public static double edge(int slot, double angle) {
        return 34 + 4.4 * Math.sin(2 * angle + slot * 1.7) + 3.1 * Math.sin(3 * angle + slot * 0.9)
                + 1.9 * Math.sin(5 * angle + slot * 2.3);
    }

    public static void arena(ServerLevel hyperspace, int island) {
        BlockPos centre = centre(island - BASE);
        clear(hyperspace, centre);
        HoopaArena.build(hyperspace, centre, island - BASE, get(island));
    }

    public static int build(ServerPlayer player, ServerLevel hyperspace, ServerLevel from, Vec3 portalBase, Vec3 normal,
                            Set<Integer> busy, boolean arena) {
        int slot = -1;
        for (int i = 1; i <= SLOTS; i++) {
            int candidate = (lastSlot + i) % SLOTS;
            if (!busy.contains(BASE + candidate)) {
                slot = candidate;
                break;
            }
        }
        if (slot < 0) return -1;
        lastSlot = slot;

        BlockPos origin = BlockPos.containing(portalBase);
        BlockPos centre = centre(slot);
        clear(hyperspace, centre);
        Zone zone = new Zone();
        zone.made = hyperspace.getGameTime();
        if (arena) {
            HoopaArena.build(hyperspace, centre, slot, zone);
            zone.types = types(from.getBiome(origin));
            zones.put(slot, zone);
            WorldData.get(player.server).setDirty();
            return BASE + slot;
        }
        tidy(hyperspace, copy(hyperspace, from, origin, centre, slot));

        zone.ax = centre.getX() + (player.getX() - origin.getX());
        zone.ay = player.getY();
        zone.az = centre.getZ() + (player.getZ() - origin.getZ());
        zone.yaw = player.getYRot();
        zone.rx = centre.getX() + (portalBase.x - origin.getX());
        zone.ry = portalBase.y;
        zone.rz = centre.getZ() + (portalBase.z - origin.getZ());
        zone.nx = normal.x;
        zone.nz = normal.z;
        edgePortal(hyperspace, centre, slot, zone);
        IslandWall.place(hyperspace, centre, slot, zone);
        FloatingBalls.scatter(hyperspace, centre, slot, zone);
        zone.types = types(from.getBiome(origin));
        zones.put(slot, zone);
        WorldData.get(player.server).setDirty();
        return BASE + slot;
    }

    private static void clear(ServerLevel hyperspace, BlockPos centre) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int x = centre.getX() - CLEAR; x <= centre.getX() + CLEAR; x++) {
            for (int z = centre.getZ() - CLEAR; z <= centre.getZ() + CLEAR; z++) {
                ChunkAccess chunk = hyperspace.getChunk(x >> 4, z >> 4);
                int top = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x & 15, z & 15);
                for (int y = hyperspace.getMinBuildHeight(); y <= top; y++) {
                    if (!chunk.getBlockState(pos.set(x, y, z)).isAir()) hyperspace.setBlock(pos, AIR, QUIET);
                }
            }
        }
    }

    private static BlockState dry(BlockState state) {
        if (!state.getFluidState().is(FluidTags.WATER)) return state;
        if (state.hasProperty(BlockStateProperties.WATERLOGGED)) return state.setValue(BlockStateProperties.WATERLOGGED, false);
        return AIR;
    }

    private static boolean skipped(BlockState state, ServerLevel from, BlockPos pos) {
        if (skippedHere(state, from, pos)) return true;
        for (Direction dir : Direction.values()) {
            BlockPos side = pos.relative(dir);
            BlockState other = from.getBlockState(side);
            if (other.is(state.getBlock()) && skippedHere(other, from, side)) return true;
        }
        return false;
    }

    private static boolean skippedHere(BlockState state, ServerLevel from, BlockPos pos) {
        if (state.hasBlockEntity() || state.getMenuProvider(from, pos) != null) return true;
        String id = BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
        return SKIPPED_BLOCKS.contains(id) || SKIPPED_MODS.contains(id.substring(0, id.indexOf(':')));
    }

    private static BlockState underground(BlockState state, BlockState rock) {
        if (state.isAir() || !state.getFluidState().isEmpty()) return rock;
        String id = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
        if (id.contains("ore") || id.startsWith("raw_") || id.contains("amethyst") || id.contains("dripstone")
                || id.contains("lichen") || id.contains("cobweb")) {
            return rock;
        }
        return state;
    }

    private static boolean covered(ServerLevel from, BlockPos origin) {
        if (from.dimensionType().hasCeiling()) return true;
        int roofed = 0;
        for (int dx = -COVER_REACH; dx <= COVER_REACH; dx += COVER_REACH / 2) {
            for (int dz = -COVER_REACH; dz <= COVER_REACH; dz += COVER_REACH / 2) {
                if (rockAbove(from, origin.getX() + dx, origin.getY() + 3, origin.getZ() + dz)) roofed++;
            }
        }
        return roofed >= COVER_NEEDED;
    }

    private static boolean rockAbove(ServerLevel from, int x, int y, int z) {
        int top = from.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, y, z);
        int run = 0;
        for (; y < top; y++) {
            run = natural(from.getBlockState(pos.setY(y))) ? run + 1 : 0;
            if (run >= CEILING) return true;
        }
        return false;
    }

    private static boolean solid(BlockGetter level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return !state.getCollisionShape(level, pos).isEmpty() || !state.getFluidState().isEmpty();
    }

    private static int[] column(ChunkAccess chunk, int x, int z, int y, int lowest) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, y, z);
        int ground = y;
        if (solid(chunk, pos)) {
            while (ground < y + 6 && solid(chunk, pos.setY(ground + 1))) ground++;
            if (ground == y + 6) return new int[]{ground, ground};
        } else {
            while (ground > lowest && !solid(chunk, pos.setY(ground))) ground--;
        }
        int top = ground;
        while (top < ground + 32 && !chunk.getBlockState(pos.setY(top + 1)).isAir()) top++;
        while (top < ground + 40 && chunk.getBlockState(pos.setY(top + 1)).isAir()) top++;
        return new int[]{ground, top};
    }

    private static BlockState[] palette(ServerLevel from) {
        BlockState rock = null;
        if (from.dimension() == Level.NETHER) rock = Blocks.NETHERRACK.defaultBlockState();
        else if (from.dimension() == Level.END) rock = Blocks.END_STONE.defaultBlockState();
        if (rock != null) return new BlockState[]{rock, rock, rock};
        return new BlockState[]{Blocks.GRASS_BLOCK.defaultBlockState(), Blocks.DIRT.defaultBlockState(),
                Blocks.STONE.defaultBlockState()};
    }

    private static boolean natural(BlockState state) {
        if (!state.getFluidState().isEmpty()) return false;
        if (state.is(BlockTags.OVERWORLD_CARVER_REPLACEABLES) || state.is(BlockTags.NETHER_CARVER_REPLACEABLES)) return true;
        String id = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
        return id.contains("ore") || id.equals("end_stone");
    }

    private static int groundAt(ServerLevel from, ChunkAccess chunk, int x, int z, int top, int lowest) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, top, z);
        for (int y = top; y > lowest; y--) {
            if (natural(chunk.getBlockState(pos.setY(y))) && dense(from, x, y, z)) return y;
        }
        return lowest;
    }

    private static boolean dense(ServerLevel from, int x, int y, int z) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int filled = 0;
        int total = 0;
        for (int dy = 1; dy <= DENSE_DEPTH; dy++) {
            for (int dx = -DENSE_REACH; dx <= DENSE_REACH; dx++) {
                for (int dz = -DENSE_REACH; dz <= DENSE_REACH; dz++) {
                    total++;
                    if (solid(from, pos.set(x + dx, y - dy, z + dz))) filled++;
                }
            }
        }
        return filled >= total * DENSE_SHARE;
    }

    private static List<BlockPos> copy(ServerLevel hyperspace, ServerLevel from, BlockPos origin, BlockPos centre, int slot) {
        int lowest = from.getMinBuildHeight();
        int highest = from.getMaxBuildHeight() - 1;
        boolean covered = covered(from, origin);
        BlockState[] palette = palette(from);
        int size = REACH * 2 + 1;
        int[][] grounds = new int[size][size];
        int[][] waterTops = new int[size][size];
        int[][] tops = new int[size][size];
        boolean[][] used = new boolean[size][size];
        boolean[][] inside = new boolean[size][size];
        List<BlockPos> placed = new ArrayList<>();
        BlockPos.MutableBlockPos read = new BlockPos.MutableBlockPos();
        for (int dx = -REACH; dx <= REACH; dx++) {
            for (int dz = -REACH; dz <= REACH; dz++) {
                double distance = Math.sqrt(dx * dx + dz * dz);
                double edge = edge(slot, Math.atan2(dz, dx));
                if (distance > edge + OVERHANG) continue;
                int fromX = origin.getX() + dx;
                int fromZ = origin.getZ() + dz;
                ChunkAccess chunk = from.getChunk(fromX >> 4, fromZ >> 4);
                int surface = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, fromX & 15, fromZ & 15);
                int ground;
                int top;
                if (covered) {
                    int[] heights = column(chunk, fromX, fromZ, origin.getY(), lowest);
                    ground = heights[0];
                    top = heights[1];
                } else {
                    ground = groundAt(from, chunk, fromX, fromZ, Math.min(surface, highest), lowest);
                    top = surface;
                }
                if (ground <= lowest) continue;
                int i = dx + REACH;
                int j = dz + REACH;
                used[i][j] = true;
                inside[i][j] = distance <= edge;
                int waterTop = ground;
                while (waterTop < top && !chunk.getBlockState(read.set(fromX, waterTop + 1, fromZ)).getFluidState().isEmpty()) {
                    waterTop++;
                }
                grounds[i][j] = ground;
                waterTops[i][j] = waterTop;
                tops[i][j] = top;
            }
        }

        int[][] raised = spread(waterTops, inside, true);
        int[][] fills = spread(raised, inside, false);

        Map<Long, Integer> bottoms = new HashMap<>();
        List<BlockPos> fluids = new ArrayList<>();
        for (int i = 0; i < size; i++) {
            for (int j = 0; j < size; j++) {
                if (!used[i][j]) continue;
                int dx = i - REACH;
                int dz = j - REACH;
                double distance = Math.sqrt(dx * dx + dz * dz);
                double edge = edge(slot, Math.atan2(dz, dx));
                int fromX = origin.getX() + dx;
                int fromZ = origin.getZ() + dz;
                ChunkAccess chunk = from.getChunk(fromX >> 4, fromZ >> 4);
                int ground = grounds[i][j];
                int fill = ground;
                if (inside[i][j] && fills[i][j] > waterTops[i][j] && open(chunk, read, fromX, fromZ, ground, fills[i][j])) {
                    fill = fills[i][j];
                }
                int bottom = ground + 1;
                if (inside[i][j]) {
                    double out = distance / edge;
                    int depth = (int) Math.round(DEEP * Math.sqrt(Math.max(0, 1 - out * out)));
                    bottom = Math.min(ground, origin.getY()) - 4 - depth;
                }
                int toX = centre.getX() + dx;
                int toZ = centre.getZ() + dz;
                bottoms.put(BlockPos.asLong(toX, 0, toZ), bottom);
                BlockState groundBlock = chunk.getBlockState(read.set(fromX, ground, fromZ));
                BlockState groundCover = chunk.getBlockState(read.set(fromX, ground + 1, fromZ));
                for (int y = Math.max(bottom, lowest); y <= Math.min(Math.max(tops[i][j], fill), highest); y++) {
                    BlockState state = chunk.getBlockState(read.set(fromX, y, fromZ));
                    if (!inside[i][j] && !state.is(BlockTags.LEAVES)) continue;
                    if (y < ground) {
                        state = underground(state, palette[2]);
                    } else if (y > ground && y <= fill && (state.isAir() || !state.getFluidState().isEmpty()
                            || state.getCollisionShape(chunk, read).isEmpty())) {
                        if (y == fill) state = groundBlock;
                        else state = y == fill - 1 ? palette[1] : palette[2];
                    }
                    state = dry(state);
                    if (state.isAir() || skipped(state, from, read)) continue;
                    BlockPos to = new BlockPos(toX, y, toZ);
                    hyperspace.setBlock(to, state, QUIET);
                    placed.add(to);
                    if (!state.getFluidState().isEmpty()) fluids.add(to);
                }
                BlockPos above = new BlockPos(toX, fill + 1, toZ);
                if (inside[i][j] && fill > ground && groundCover.is(Blocks.SNOW) && hyperspace.getBlockState(above).isAir()) {
                    hyperspace.setBlock(above, groundCover, QUIET);
                    placed.add(above);
                }
            }
        }
        sealFluids(hyperspace, fluids, bottoms, centre, slot, palette[2]);
        return placed;
    }

    private static int[][] spread(int[][] heights, boolean[][] inside, boolean highest) {
        int size = heights.length;
        int[][] result = new int[size][size];
        for (int i = 0; i < size; i++) {
            for (int j = 0; j < size; j++) {
                if (!inside[i][j]) continue;
                int height = heights[i][j];
                for (int x = Math.max(0, i - PIT); x <= Math.min(size - 1, i + PIT); x++) {
                    for (int z = Math.max(0, j - PIT); z <= Math.min(size - 1, j + PIT); z++) {
                        if (!inside[x][z]) continue;
                        height = highest ? Math.max(height, heights[x][z]) : Math.min(height, heights[x][z]);
                    }
                }
                result[i][j] = height;
            }
        }
        return result;
    }

    private static void sealFluids(ServerLevel hyperspace, List<BlockPos> fluids, Map<Long, Integer> bottoms, BlockPos centre,
                                   int slot, BlockState rock) {
        for (BlockPos pos : fluids) {
            for (BlockPos side : new BlockPos[]{pos.below(), pos.north(), pos.south(), pos.east(), pos.west()}) {
                if (!hyperspace.getBlockState(side).isAir()) continue;
                int dx = side.getX() - centre.getX();
                int dz = side.getZ() - centre.getZ();
                boolean outside = Math.sqrt(dx * dx + dz * dz) > edge(slot, Math.atan2(dz, dx));
                Integer bottom = bottoms.get(BlockPos.asLong(side.getX(), 0, side.getZ()));
                if (outside || bottom == null || side.getY() < bottom || side.getY() < pos.getY()) {
                    hyperspace.setBlock(side, rock, QUIET);
                }
            }
        }
    }

    private static boolean open(ChunkAccess chunk, BlockPos.MutableBlockPos read, int x, int z, int ground, int fill) {
        for (int y = ground + 1; y <= fill; y++) {
            BlockState state = chunk.getBlockState(read.set(x, y, z));
            if (!state.isAir() && state.getFluidState().isEmpty() && !state.canBeReplaced()) return false;
        }
        return true;
    }

    private static void tidy(ServerLevel level, List<BlockPos> placed) {
        Map<BlockPos, Integer> logDistances = new HashMap<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        List<BlockPos> leaves = new ArrayList<>();
        for (BlockPos pos : placed) {
            BlockState state = level.getBlockState(pos);
            if (state.is(BlockTags.LEAVES)) {
                leaves.add(pos);
            } else if (state.is(BlockTags.LOGS)) {
                logDistances.put(pos, 0);
                queue.add(pos);
            }
        }
        while (!queue.isEmpty()) {
            BlockPos pos = queue.poll();
            int distance = logDistances.get(pos);
            if (distance >= 6) continue;
            for (Direction dir : Direction.values()) {
                BlockPos next = pos.relative(dir);
                if (logDistances.containsKey(next) || !level.getBlockState(next).is(BlockTags.LEAVES)) continue;
                logDistances.put(next, distance + 1);
                queue.add(next);
            }
        }
        ArrayDeque<BlockPos> check = new ArrayDeque<>(placed);
        for (BlockPos pos : leaves) {
            if (logDistances.containsKey(pos)) continue;
            level.setBlock(pos, AIR, QUIET);
            for (Direction dir : Direction.values()) check.add(pos.relative(dir));
        }
        int limit = placed.size() * 3 + 10000;
        while (!check.isEmpty() && limit-- > 0) {
            BlockPos pos = check.poll();
            BlockState state = level.getBlockState(pos);
            if (state.isAir() || !state.getFluidState().isEmpty() && state.getBlock() instanceof LiquidBlock) continue;
            boolean falls = state.getBlock() instanceof FallingBlock && FallingBlock.isFree(level.getBlockState(pos.below()));
            if (!falls && state.canSurvive(level, pos)) continue;
            level.setBlock(pos, state.getFluidState().createLegacyBlock(), QUIET);
            for (Direction dir : Direction.values()) check.add(pos.relative(dir));
        }
    }

    static List<String> types(Holder<Biome> biome) {
        String path = biome.unwrapKey().map(key -> key.location().getPath()).orElse("");
        if (biome.is(BiomeTags.IS_NETHER)) return List.of("fire", "dark");
        if (biome.is(BiomeTags.IS_END)) return List.of("dragon", "psychic");
        if (path.contains("deep_dark")) return List.of("ghost", "dark");
        if (path.contains("swamp") || path.contains("bog") || path.contains("marsh")) return List.of("poison", "water");
        if (biome.is(BiomeTags.IS_OCEAN) || biome.is(BiomeTags.IS_DEEP_OCEAN)) return List.of("water");
        if (biome.is(BiomeTags.IS_RIVER)) return List.of("water", "normal");
        if (biome.is(BiomeTags.IS_BEACH)) return List.of("water", "ground");
        if (path.contains("mushroom")) return List.of("psychic", "fairy");
        if (path.contains("cherry") || path.contains("flower") || path.contains("meadow") || path.contains("lavender")) {
            return List.of("fairy", "grass");
        }
        if (path.contains("dark_forest") || path.contains("dead") || path.contains("spooky")) return List.of("ghost", "dark");
        if (biome.is(BiomeTags.IS_JUNGLE)) return List.of("bug", "grass");
        if (path.contains("desert") || path.contains("dune")) return List.of("ground", "fire");
        if (biome.is(BiomeTags.IS_BADLANDS)) return List.of("ground", "rock");
        if (path.contains("ice") || path.contains("frozen") || path.contains("snow") || path.contains("tundra")) return List.of("ice");
        if (path.contains("windswept")) return List.of("flying", "fighting");
        if (path.contains("stony") || path.contains("crag")) return List.of("rock", "steel");
        if (path.contains("peak") || path.contains("slope")) return List.of("dragon", "flying");
        if (biome.is(BiomeTags.IS_SAVANNA)) return List.of("normal", "fire");
        if (path.contains("cave")) return List.of("rock", "steel");
        if (biome.is(BiomeTags.IS_FOREST) || biome.is(BiomeTags.IS_TAIGA)) return List.of("grass", "bug");
        if (path.contains("plains")) return List.of("normal", "electric");
        return List.of("normal", "grass");
    }
}
