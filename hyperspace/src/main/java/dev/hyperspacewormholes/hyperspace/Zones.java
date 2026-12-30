package dev.hyperspacewormholes.hyperspace;

import java.util.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.*;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.*;

public class Zones {
    public static final int FIRST_ID = 1000;
    public static final int SLOTS = 64;
    public static final int SPACING = 300;
    public static final int ROW_Z = 20000;
    static final int NO_UPDATES = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;

    private static final int CLEAR = 55;
    private static final int PORTAL_TRIES = 16;
    private static final double PORTAL_INSET = 5;
    private static final double LANDING_DISTANCE = 3;
    private static final double UNEVEN_PENALTY = 50;
    private static final double MAX_CLIMB = 24;
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();

    private static Map<Integer, Zone> zones = new HashMap<>();
    private static int lastSlot = -1;

    public static class Zone {
        double x, y, z;
        double portalX, portalY, portalZ;
        double normalX, normalZ;
        double middleY;
        float yaw;
        long createdAt;
        List<String> types = new ArrayList<>();

        void setPortal(Vec3 base, Vec3 normal) {
            portalX = base.x;
            portalY = base.y;
            portalZ = base.z;
            normalX = normal.x;
            normalZ = normal.z;
        }

        Vec3 getPortalPos() {
            return new Vec3(portalX, portalY, portalZ);
        }

        Vec3 getPortalNormal() {
            return new Vec3(normalX, 0, normalZ);
        }

        void arriveInFront(double distance) {
            x = portalX + normalX * distance;
            y = portalY;
            z = portalZ + normalZ * distance;
            yaw = HoopaFeed.getYawTo(Vec3.ZERO, getPortalNormal());
        }
    }

    public static void register() {
        ServerLifecycleEvents.SERVER_STARTED.register(server -> zones = WorldData.get(server).zones);
    }

    public static boolean isZone(int island) {
        return island >= FIRST_ID && zones.containsKey(island - FIRST_ID);
    }

    public static Zone get(int island) {
        return zones.get(island - FIRST_ID);
    }

    public static BlockPos getCentre(int slot) {
        return new BlockPos(slot * SPACING, 64, ROW_Z);
    }

    public static BlockPos getMiddle(int island) {
        return getCentre(island - FIRST_ID).atY((int) Math.round(get(island).middleY));
    }

    public static int getIslandAt(BlockPos pos) {
        int slot = Math.floorDiv(pos.getX() + SPACING / 2, SPACING);
        if (slot < 0 || slot >= SLOTS || Math.abs(pos.getZ() - ROW_Z) > SPACING / 2) return -1;
        return FIRST_ID + slot;
    }

    public static boolean isLeftover(BlockPos pos, long spawnTime) {
        int island = getIslandAt(pos);
        return island >= 0 && (!isZone(island) || spawnTime < get(island).createdAt);
    }

    public static double getEdgeRadius(int slot, double angle) {
        return 34 + 4.4 * Math.sin(2 * angle + slot * 1.7) + 3.1 * Math.sin(3 * angle + slot * 0.9)
                + 1.9 * Math.sin(5 * angle + slot * 2.3);
    }

    static double getEdgeRadius(int slot, int dx, int dz) {
        return getEdgeRadius(slot, Math.atan2(dz, dx));
    }

    static double getDistance(int dx, int dz) {
        return Math.sqrt(dx * dx + dz * dz);
    }

    public static void removeIsland(ServerLevel level, int island) {
        if (!isZone(island)) return;
        BlockPos centre = getCentre(island - FIRST_ID);
        AABB area = new AABB(centre).inflate(CLEAR, level.getHeight(), CLEAR);
        level.getEntitiesOfClass(Entity.class, area, entity -> !(entity instanceof Player)).forEach(Entity::discard);
        clearSlot(level, centre);
        zones.remove(island - FIRST_ID);
    }

    public static int build(ServerPlayer player, Vec3 portalBase, Vec3 normal, Set<Integer> busy, boolean arena) {
        int slot = findFreeSlot(busy);
        if (slot < 0) return -1;
        lastSlot = slot;
        ServerLevel from = player.serverLevel();
        ServerLevel hyperspace = from.getServer().getLevel(Hyperspace.HYPERSPACE);
        BlockPos origin = BlockPos.containing(portalBase);
        BlockPos centre = getCentre(slot);
        clearSlot(hyperspace, centre);
        Zone zone = new Zone();
        zone.createdAt = hyperspace.getGameTime();
        zone.types = BiomeTypes.get(from.getBiome(origin));
        if (arena) {
            HoopaArena.build(hyperspace, centre, slot, zone);
        } else {
            new IslandCopier(hyperspace, centre, slot, from, origin).copy();
            zone.x = centre.getX() + (player.getX() - origin.getX());
            zone.y = player.getY();
            zone.z = centre.getZ() + (player.getZ() - origin.getZ());
            zone.yaw = player.getYRot();
            zone.setPortal(new Vec3(centre.getX() + (portalBase.x - origin.getX()), portalBase.y,
                    centre.getZ() + (portalBase.z - origin.getZ())), normal);
            placePortalAtEdge(hyperspace, centre, slot, zone);
            IslandWall.placePortal(hyperspace, centre, slot, zone);
            FloatingBalls.scatter(hyperspace, centre, slot, zone);
        }
        zones.put(slot, zone);
        return FIRST_ID + slot;
    }

    private static int findFreeSlot(Set<Integer> busy) {
        for (int i = 1; i <= SLOTS; i++) {
            int slot = (lastSlot + i) % SLOTS;
            if (!busy.contains(FIRST_ID + slot)) return slot;
        }
        return -1;
    }

    private static void placePortalAtEdge(ServerLevel level, BlockPos centre, int slot, Zone zone) {
        int middle = findStandingHeight(level, centre.getX(), centre.getZ());
        zone.middleY = middle == Integer.MIN_VALUE ? zone.y : middle;
        double bestScore = Double.MAX_VALUE;
        for (int i = 0; i < PORTAL_TRIES; i++) {
            double angle = (i + slot * 0.37) * Math.PI * 2 / PORTAL_TRIES;
            double radius = getEdgeRadius(slot, angle) - PORTAL_INSET;
            double inwardX = -Math.cos(angle), inwardZ = -Math.sin(angle);
            double x = centre.getX() + Math.round(-inwardX * radius) + 0.5;
            double z = centre.getZ() + Math.round(-inwardZ * radius) + 0.5;
            int y = findStandingHeight(level, Mth.floor(x), Mth.floor(z));
            if (y == Integer.MIN_VALUE) continue;

            double arrivalX = x + inwardX * LANDING_DISTANCE;
            double arrivalZ = z + inwardZ * LANDING_DISTANCE;
            int arrivalY = findStandingHeight(level, Mth.floor(arrivalX), Mth.floor(arrivalZ));
            double score = Math.abs(y - zone.middleY) + (arrivalY == y ? 0 : UNEVEN_PENALTY);
            if (score >= bestScore) continue;
            bestScore = score;
            zone.setPortal(new Vec3(x, y, z), new Vec3(inwardX, 0, inwardZ));
        }

        if (bestScore == Double.MAX_VALUE) return;
        zone.arriveInFront(LANDING_DISTANCE);
        // Nobody would find a legendary on top of a tower
        if (Math.abs(zone.middleY - zone.y) > MAX_CLIMB) zone.middleY = zone.y;
        clearRoom(level, BlockPos.containing(zone.getPortalPos()));
        clearRoom(level, BlockPos.containing(zone.x, zone.y, zone.z));
    }

    private static int findStandingHeight(ServerLevel level, int x, int z) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int y = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1; y >= level.getMinBuildHeight(); y--) {
            BlockState state = level.getBlockState(pos.set(x, y, z));
            boolean isTree = state.is(BlockTags.LEAVES) || state.is(BlockTags.LOGS);
            if (!isTree && !state.getCollisionShape(level, pos).isEmpty()) return y + 1;
        }
        return Integer.MIN_VALUE;
    }

    private static void clearRoom(ServerLevel level, BlockPos base) {
        for (BlockPos pos : BlockPos.betweenClosed(base.offset(-1, 0, -1), base.offset(1, 3, 1))) {
            if (!level.getBlockState(pos).isAir()) level.setBlock(pos, AIR, NO_UPDATES);
        }
    }

    private static void clearSlot(ServerLevel hyperspace, BlockPos centre) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int x = centre.getX() - CLEAR; x <= centre.getX() + CLEAR; x++) {
            for (int z = centre.getZ() - CLEAR; z <= centre.getZ() + CLEAR; z++) {
                ChunkAccess chunk = hyperspace.getChunk(x >> 4, z >> 4);
                int top = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x & 15, z & 15);
                for (int y = hyperspace.getMinBuildHeight(); y <= top; y++) {
                    if (!chunk.getBlockState(pos.set(x, y, z)).isAir()) hyperspace.setBlock(pos, AIR, NO_UPDATES);
                }
            }
        }
    }
}
