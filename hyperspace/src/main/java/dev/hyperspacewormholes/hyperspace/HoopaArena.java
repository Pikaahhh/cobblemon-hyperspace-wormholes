package dev.hyperspacewormholes.hyperspace;

import java.util.List;
import java.util.stream.Stream;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

// x and z are blocks from the middle of the island but y is a real height. Don't mix them up
public final class HoopaArena {
    private static final int GROUND_Y = 64;
    private static final int FLOOR_RADIUS = 24;
    private static final int REACH = 48;
    private static final int DEPTH = 20;
    private static final int CLIFF_Z = 30;
    private static final int CLIFF_HEIGHT = 5, CLIFF_BLEND = 13;
    private static final int OAKS = 16;
    private static final int FALLEN_ROCKS = 6;
    private static final int FLOWER_PATCHES = 7;
    private static final long SEED = 63352;
    private static final double ISLAND_RADIUS = 43;
    private static final double PORTAL_GAP = 0.3;
    private static final double PATCH_SPREAD = 2.5;

    private static final BlockState GRASS = Blocks.GRASS_BLOCK.defaultBlockState();
    private static final BlockState DIRT = Blocks.DIRT.defaultBlockState();
    private static final BlockState STONE = Blocks.STONE.defaultBlockState();
    private static final BlockState ANDESITE = Blocks.ANDESITE.defaultBlockState();
    private static final BlockState MOSS = Blocks.MOSS_BLOCK.defaultBlockState();
    private static final BlockState LOG = Blocks.OAK_LOG.defaultBlockState();
    private static final BlockState LEAVES = Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
    private static final List<BlockState> FLOWERS =
            Stream.of(Blocks.DANDELION, Blocks.POPPY, Blocks.OXEYE_DAISY, Blocks.CORNFLOWER, Blocks.AZURE_BLUET)
                    .map(Block::defaultBlockState).toList();

    private final ServerLevel level;
    private final BlockPos centre;
    private final RandomSource random;
    // 0 to 3 are for the hills, 4 and 5 for the edge of the island, 6 for the cliff and its stripes
    private final double[] waveOffsets = new double[7];
    private final int[][] groundHeights = new int[REACH * 2 + 1][REACH * 2 + 1];
    private final int floorY;

    private interface ColumnBuilder {
        void build(int x, int z);
    }

    private HoopaArena(ServerLevel level, BlockPos centre, RandomSource random) {
        this.level = level;
        this.centre = centre;
        this.random = random;
        for (int i = 0; i < waveOffsets.length; i++) waveOffsets[i] = randomAngle();
        floorY = (int) Math.round(getHillHeight(0, CLIFF_Z - 2));
    }

    // These all share the same random numbers and have to stay in this order
    public static void build(ServerLevel level, BlockPos centre, int slot, Zones.Zone zone) {
        HoopaArena arena = new HoopaArena(level, centre, RandomSource.create(SEED + slot));
        arena.placeGround();
        arena.placeRockFaces();
        for (int i = 0; i < OAKS; i++) arena.placeOak(arena.randomAngle(), 33 + arena.random.nextDouble() * 8);
        for (int i = 0; i < FALLEN_ROCKS; i++) arena.placeFallenRock(i % 2 == 0 ? 1 : -1);
        arena.forEachColumn(arena::placeGrass);
        arena.placeFlowers();
        arena.setPortalPos(zone);
        Hyperspace.LOGGER.debug("[hoopa] built the arena on island slot {}", slot);
    }

    private double randomAngle() {
        return random.nextDouble() * Mth.TWO_PI;
    }

    private double getDistance(int x, int z) {
        return Math.sqrt(x * x + z * z);
    }

    private double getEdgeDistance(int x, int z) {
        double angle = Math.atan2(z, x);
        return ISLAND_RADIUS + 2.2 * Math.sin(3 * angle + waveOffsets[4]) + 1.3 * Math.sin(5 * angle + waveOffsets[5]);
    }

    private boolean isInside(int x, int z) {
        return Math.abs(x) <= REACH && Math.abs(z) <= REACH && getDistance(x, z) <= getEdgeDistance(x, z);
    }

    private void forEachColumn(ColumnBuilder column) {
        for (int x = -REACH; x <= REACH; x++) {
            for (int z = -REACH; z <= REACH; z++) {
                if (isInside(x, z)) column.build(x, z);
            }
        }
    }

    private void setBlock(int x, int y, int z, BlockState state) {
        level.setBlock(centre.offset(x, 0, z).atY(y), state, Zones.NO_UPDATES);
    }

    private BlockState getBlock(int x, int y, int z) {
        return level.getBlockState(centre.offset(x, 0, z).atY(y));
    }

    private int getGroundY(int x, int z) {
        return groundHeights[x + REACH][z + REACH];
    }

    private double getWave(int x, int z) {
        return (Math.sin(x * 0.19 + waveOffsets[0])
                + Math.sin(z * 0.23 + waveOffsets[1])
                + Math.sin((x + z) * 0.13 + waveOffsets[2])
                + Math.sin((x - z) * 0.31 + waveOffsets[3])) / 2.5;
    }

    private double getHillHeight(int x, int z) {
        return GROUND_Y + Math.max(0, getDistance(x, z) - FLOOR_RADIUS - 2) * 0.55 * (1 + 0.8 * getWave(x, z));
    }

    private int getSideDistance(int x) {
        return Math.max(0, Math.abs(x) - 2);
    }

    private double getCliffZ(int x) {
        return CLIFF_Z + Math.min(getSideDistance(x) / 3.0, 1) * 2.2 * Math.sin(x * 0.5 + waveOffsets[6]);
    }

    private double getHeight(int x, int z) {
        boolean inFrontOfPortal = Math.abs(x) <= 2 && z >= CLIFF_Z - 3 && z < CLIFF_Z;
        if (inFrontOfPortal) return floorY;

        double hill = getHillHeight(x, z);
        double blend = Math.min(1, getSideDistance(x) / (double) CLIFF_BLEND);
        double strength = 1 - blend * blend * (3 - 2 * blend);
        double cliffDistance = getCliffZ(x) - z;
        if (cliffDistance > 0) {
            double flatness = 1 - Mth.clamp((cliffDistance - 2) / 5, 0, 1);
            return Mth.lerp(strength * flatness, hill, floorY);
        }
        double bumps = getSideDistance(x) == 0 ? 0 : getWave(x * 3, z * 3);
        double cliffTop = floorY + CLIFF_HEIGHT + bumps - cliffDistance * 0.3;
        return Mth.lerp(strength, hill, Math.max(hill, cliffTop));
    }

    private void placeGround() {
        forEachColumn((x, z) -> {
            int topY = (int) Math.round(getHeight(x, z));
            groundHeights[x + REACH][z + REACH] = topY;
            double edgeProgress = getDistance(x, z) / getEdgeDistance(x, z);
            double depth = DEPTH * Math.sqrt(Math.max(0, 1 - edgeProgress * edgeProgress));
            int bottomY = Math.min(topY, GROUND_Y) - 4 - (int) Math.round(depth);
            for (int y = bottomY; y < topY; y++) {
                setBlock(x, y, z, y >= topY - 3 ? DIRT : STONE);
            }
            setBlock(x, topY, z, GRASS);
        });
    }

    private void placeRockFaces() {
        forEachColumn((x, z) -> {
            int lowest = getGroundY(x, z);
            for (Direction side : Direction.Plane.HORIZONTAL) {
                int nx = x + side.getStepX(), nz = z + side.getStepZ();
                if (isInside(nx, nz)) lowest = Math.min(lowest, getGroundY(nx, nz));
            }
            for (int y = lowest + 1; y <= getGroundY(x, z) - 2; y++) {
                boolean inStripe = Math.sin(y * 1.3 + x * 0.4 + z * 0.3 + waveOffsets[6]) > 0.3;
                setBlock(x, y, z, inStripe ? ANDESITE : STONE);
            }
        });
    }

    private void placeOak(double angle, double distance) {
        int x = (int) Math.round(Math.cos(angle) * distance);
        int z = (int) Math.round(Math.sin(angle) * distance);
        boolean blocksCliff = z > 8 && Math.abs(x) < z * 0.8;
        if (!isInside(x, z) || blocksCliff || getDistance(x, z) <= FLOOR_RADIUS + 3) return;
        int baseY = getGroundY(x, z);
        int height = 5 + random.nextInt(3);
        int crownY = baseY + height;
        if (!getBlock(x, baseY, z).is(Blocks.GRASS_BLOCK)) return;

        for (int y = 1; y <= height; y++) {
            setBlock(x, baseY + y, z, LOG);
        }
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                for (int dy = -2; dy <= 2; dy++) {
                    double size = dx * dx + dz * dz + dy * dy * 1.6;
                    if (size > 9.5 || size > 7 && random.nextFloat() < 0.4) continue;
                    boolean isTrunk = dx == 0 && dz == 0 && dy <= 0;
                    if (isTrunk || !getBlock(x + dx, crownY + dy, z + dz).isAir()) continue;
                    setBlock(x + dx, crownY + dy, z + dz, LEAVES);
                }
            }
        }
    }

    private void placeFallenRock(int direction) {
        int radius = 1 + random.nextInt(2);
        int x = direction * (radius + 3 + random.nextInt(8));
        int z = (int) Math.round(getCliffZ(x)) - 1 - random.nextInt(3);
        if (!isInside(x, z)) return;

        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                for (int dy = -1; dy <= radius; dy++) {
                    double size = (dx * dx + dz * dz) / (double) (radius * radius) + dy * dy / (radius * 1.3 * radius * 1.3);
                    if (size > 1 - random.nextDouble() * 0.12) continue;
                    boolean isMossy = dy >= radius - 1 && random.nextFloat() < 0.5;
                    setBlock(x + dx, getGroundY(x, z) + dy, z + dz, isMossy ? MOSS : chooseRock());
                }
            }
        }
    }

    private BlockState chooseRock() {
        return random.nextBoolean() ? ANDESITE : STONE;
    }

    private void placeGrass(int x, int z) {
        int y = getGroundY(x, z);
        if (!getBlock(x, y, z).is(Blocks.GRASS_BLOCK) || !getBlock(x, y + 1, z).isAir()) return;
        boolean onFloor = getDistance(x, z) < FLOOR_RADIUS;
        float roll = random.nextFloat();
        if (!onFloor && roll < 0.08 && getBlock(x, y + 2, z).isAir()) {
            BlockState tall = Blocks.TALL_GRASS.defaultBlockState();
            setBlock(x, y + 1, z, tall.setValue(DoublePlantBlock.HALF, DoubleBlockHalf.LOWER));
            setBlock(x, y + 2, z, tall.setValue(DoublePlantBlock.HALF, DoubleBlockHalf.UPPER));
        } else if (roll < 0.08 + 0.6 * (onFloor ? 0.6 : 1)) {
            setBlock(x, y + 1, z, Blocks.SHORT_GRASS.defaultBlockState());
        }
    }

    private void placeFlowers() {
        int first = random.nextInt(FLOWERS.size());
        for (int i = 0; i < FLOWER_PATCHES; i++) {
            double angle = randomAngle();
            double distance = FLOOR_RADIUS - 4 + random.nextDouble() * 16;
            BlockState flower = FLOWERS.get((first + i) % FLOWERS.size());
            int amount = 5 + random.nextInt(6);
            for (int j = 0; j < amount; j++) {
                int x = (int) Math.round(Math.cos(angle) * distance + random.nextGaussian() * PATCH_SPREAD);
                int z = (int) Math.round(Math.sin(angle) * distance + random.nextGaussian() * PATCH_SPREAD);
                if (!isInside(x, z)) continue;
                int y = getGroundY(x, z);
                BlockState above = getBlock(x, y + 1, z);
                boolean clear = above.isAir() || above.is(Blocks.SHORT_GRASS);
                if (clear && getBlock(x, y, z).is(Blocks.GRASS_BLOCK)) setBlock(x, y + 1, z, flower);
            }
        }
    }

    private void setPortalPos(Zones.Zone zone) {
        zone.portalX = zone.x = centre.getX() + 0.5;
        zone.portalY = zone.y = floorY + 1;
        zone.portalZ = centre.getZ() + CLIFF_Z - PORTAL_GAP;
        zone.z = zone.portalZ - Trips.ARRIVAL_DISTANCE;
        zone.normalX = 0;
        zone.normalZ = -1;
        zone.yaw = 180;
        zone.middleY = getGroundY(0, 0) + 1;
    }
}
