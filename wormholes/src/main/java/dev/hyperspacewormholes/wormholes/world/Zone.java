package dev.hyperspacewormholes.wormholes.world;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.IntStream;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

// A game map that's been built into an Ultra world. x0, y0 and z0 are its lowest corner. movedX and movedZ are how far
// this copy is from the first one
public record Zone(ZoneShape shape, int x0, int y0, int z0, int ceiling, int repeat, ZoneLayout layout, int movedX, int movedZ) {
    private static final int REPEAT = 10_000;
    private static final Map<String, Zone> LOADED_ZONES = new ConcurrentHashMap<>();

    public record Exit(Vec3 centre, float yaw, float pitch, float radius) {}

    public static Zone get(String name) {
        return LOADED_ZONES.computeIfAbsent(name, Zone::load);
    }

    public static Zone createCustom(Vec3 arrival, float yaw, @Nullable Vec3 spot, Exit exit, List<Wall> walls) {
        BlockPos at = BlockPos.containing(arrival);
        ZoneLayout layout = ZoneLayout.create(arrival, yaw, spot, exit, walls);
        return new Zone(ZoneShape.EMPTY, at.getX(), at.getY(), at.getZ(), Integer.MAX_VALUE, 0, layout, 0, 0);
    }

    public Zone withLayout(Vec3 arrival, float yaw, @Nullable Vec3 spot, Vec3 wormhole, float wormholeYaw, List<Wall> walls) {
        Exit oldExit = layout.exit();
        Exit exit = new Exit(wormhole.add(0, oldExit.radius, 0), wormholeYaw, oldExit.pitch, oldExit.radius);
        return new Zone(shape, x0, y0, z0, ceiling, repeat, ZoneLayout.create(arrival, yaw, spot, exit, walls), 0, 0);
    }

    // The rocks and trees have files here too, but only full maps have a way out
    static boolean exists(String name) {
        return TemplateTiles.exists("zones/" + name) && TemplateTiles.readData("zones/" + name).contains("exit");
    }

    private static Zone load(String name) {
        CompoundTag data = TemplateTiles.readData("zones/" + name);
        TemplateTiles.Columns columns = TemplateTiles.readColumns("zones/" + name, data);
        int[] corner = data.getIntArray("corner");
        int[] size = data.getIntArray("size");
        int[] arrival = data.getIntArray("arrival");
        int[] spot = data.getIntArray("spot");
        double[] exit = IntStream.of(data.getIntArray("exit")).mapToDouble(Float::intBitsToFloat).toArray();
        ZoneShape shape = new ZoneShape(size[0], size[2], columns.palette(), data.getByteArray("walk"), columns.starts(), columns.runs(),
                ZoneShape.Ground.load(name), new ConcurrentHashMap<>());
        Exit wormhole = null;
        if (exit.length > 0) {
            wormhole = new Exit(new Vec3(exit[0], exit[1], exit[2]), (float) exit[3], (float) exit[4], (float) exit[5]);
        }
        int repeat = name.startsWith("wilds_") ? 0 : REPEAT;
        ZoneLayout layout = new ZoneLayout(new BlockPos(arrival[0], arrival[1], arrival[2]), 0, data.getFloat("yaw"),
                new BlockPos(spot[0], spot[1], spot[2]), 0, wormhole, null, false);
        return new Zone(shape, corner[0], corner[1], corner[2], data.getInt("ceiling"), repeat, layout, 0, 0);
    }

    public static BlockState getBlock(String id) {
        return BuiltInRegistries.BLOCK.get(ResourceLocation.parse(id)).defaultBlockState();
    }

    public BlockPos arrival() {
        return layout.arrival();
    }

    public float yaw() {
        return layout.yaw();
    }

    public @Nullable BlockPos spot() {
        return layout.spot();
    }

    public @Nullable Exit exit() {
        return layout.exit();
    }

    public @Nullable List<Wall> walls() {
        return layout.walls();
    }

    public boolean closed() {
        return layout.closed();
    }

    // Zones repeat every 10,000 blocks and this gets the closest one. The wilds ones only exist once
    public Zone getNearest(double x, double z) {
        int dx = getCopyOffset(x, x0, shape.sx());
        int dz = getCopyOffset(z, z0, shape.sz());
        if (dx == 0 && dz == 0) return this;
        return new Zone(shape, x0 + dx, y0, z0 + dz, ceiling, repeat, layout.moveBy(dx, 0, dz), movedX + dx, movedZ + dz);
    }

    Zone moveTo(int x, int raise, int z) {
        int dx = x - x0 - shape.sx() / 2;
        int dz = z - z0 - shape.sz() / 2;
        ZoneLayout movedLayout = layout.moveBy(dx, raise, dz);
        return new Zone(shape, x0 + dx, y0 + raise, z0 + dz, ceiling + raise, 0, movedLayout, movedX + dx, movedZ + dz);
    }

    int getWidth() {
        return Math.max(shape.sx(), shape.sz());
    }

    private int getCopyOffset(double value, int origin, int size) {
        if (repeat == 0) return 0;
        return (int) Math.round((value - origin - size / 2.0) / repeat) * repeat;
    }

    public double getDistanceFromCentre(int x, int z) {
        int gx = x - x0 - getCopyOffset(x, x0, shape.sx());
        int gz = z - z0 - getCopyOffset(z, z0, shape.sz());
        return Math.hypot(gx - shape.sx() / 2, gz - shape.sz() / 2);
    }

    public boolean nearestHasBlockAtOrBelow(int x, int y, int z) {
        return hasBlockAtOrBelow(x - getCopyOffset(x, x0, shape.sx()), y, z - getCopyOffset(z, z0, shape.sz()));
    }

    public double blendGround(int x, int z, double world) {
        int i = getGroundIndex(x, z);
        if (i < 0) return world;
        return world + (shape.ground().getHeight(i) - world) * shape.ground().getWeight(i);
    }

    public double getGroundWeight(int x, int z) {
        int i = getGroundIndex(x, z);
        if (i < 0) return 0;
        return shape.ground().getWeight(i);
    }

    private int getGroundIndex(int x, int z) {
        ZoneShape.Ground ground = shape.ground();
        int gx = x - getCopyOffset(x, x0, shape.sx()) - ground.x0();
        int gz = z - getCopyOffset(z, z0, shape.sz()) - ground.z0();
        if (gx < 0 || gz < 0 || gx >= ground.sx() || gz >= ground.sz()) return -1;
        return gx * ground.sz() + gz;
    }

    public boolean overlaps(int x, int z, int reach) {
        return x + reach >= x0 && x - reach < x0 + shape.sx() && z + reach >= z0 && z - reach < z0 + shape.sz();
    }

    public boolean isClearOf(Zone other, int toX, int toZ, Rotation rotation) {
        for (int gx = 0; gx < shape.sx(); gx++) {
            for (int gz = 0; gz < shape.sz(); gz++) {
                if (!shape.isFilled(gx, gz)) continue;
                BlockPos to = new BlockPos(x0 + gx - arrival().getX(), 0, z0 + gz - arrival().getZ()).rotate(rotation);
                if (other.hasBlockAtOrBelow(toX + to.getX(), Integer.MAX_VALUE, toZ + to.getZ())) return false;
            }
        }
        return true;
    }

    static Rotation getInverse(Rotation rotation) {
        return Rotation.values()[Math.floorMod(-rotation.ordinal(), 4)];
    }

    private BlockPos toShapePos(int toX, int toZ, Rotation rotation, int x, int z) {
        return new BlockPos(x - toX, 0, z - toZ).rotate(getInverse(rotation)).offset(arrival().getX() - x0, 0, arrival().getZ() - z0);
    }

    public float getDistance(int toX, int toZ, Rotation rotation, int x, int z, int pad) {
        BlockPos at = toShapePos(toX, toZ, rotation, x, z).offset(pad, 0, pad);
        int depth = shape.sz() + 2 * pad;
        if (at.getX() < 0 || at.getZ() < 0 || at.getX() >= shape.sx() + 2 * pad || at.getZ() >= depth) return Float.MAX_VALUE;
        return shape.getEdgeDistances(pad)[at.getX() * depth + at.getZ()];
    }

    public int getReach() {
        int dx = Math.max(arrival().getX() - x0, x0 + shape.sx() - 1 - arrival().getX());
        int dz = Math.max(arrival().getZ() - z0, z0 + shape.sz() - 1 - arrival().getZ());
        return Mth.ceil(Math.sqrt(dx * dx + dz * dz));
    }

    public BlockPos getCentre() {
        return new BlockPos(x0 + shape.sx() / 2, y0, z0 + shape.sz() / 2);
    }

    public void placeRotated(WorldGenLevel level, ChunkPos chunk, int toX, int toY, int toZ, Rotation rotation, boolean shade) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int x = chunk.getMinBlockX(); x <= chunk.getMaxBlockX(); x++) {
            for (int z = chunk.getMinBlockZ(); z <= chunk.getMaxBlockZ(); z++) {
                BlockPos at = toShapePos(toX, toZ, rotation, x, z);
                if (!shape.isFilled(at.getX(), at.getZ())) continue;
                int column = at.getX() * shape.sz() + at.getZ();
                for (int run = shape.columnStarts()[column]; run < shape.columnStarts()[column + 1]; run += 3) {
                    BlockState state = shape.palette()[shape.runs()[run + 2]].rotate(rotation);
                    int bottom = toY + y0 + shape.runs()[run] - arrival().getY();
                    for (int y = bottom; y < bottom + shape.runs()[run + 1]; y++) {
                        double height = (y - toY + arrival().getY() - y0) / (double) (ceiling + 10 - y0);
                        BlockState shaded = shade ? Blends.pickBlock(state, x, y, z, height) : state;
                        level.setBlock(pos.set(x, y, z), shaded, Block.UPDATE_CLIENTS);
                    }
                }
            }
        }
    }

    int getColumnTop(int x, int z) {
        if (!shape.isFilled(x - x0, z - z0)) return Integer.MIN_VALUE;
        return y0 + shape.getTop(x - x0, z - z0);
    }

    public boolean hasBlockAtOrBelow(int x, int y, int z) {
        return shape.isFilled(x - x0, z - z0) && y0 + shape.getBottom(x - x0, z - z0) <= y;
    }

    public boolean isAllowedAt(double x, double y, double z) {
        if (isCustom()) return true;
        int gx = Mth.floor(x) - x0 - getCopyOffset(x, x0, shape.sx());
        int gz = Mth.floor(z) - z0 - getCopyOffset(z, z0, shape.sz());
        return y <= ceiling && shape.isWalkable(gx, gz);
    }

    public boolean isCustom() {
        return shape == ZoneShape.EMPTY;
    }

    public Vec3 getWallOffset(Vec3 pos) {
        return new Vec3(movedX + getCopyOffset(pos.x, x0, shape.sx()), 0, movedZ + getCopyOffset(pos.z, z0, shape.sz()));
    }

    public Vec3 stopAtWalls(Vec3 pos, Vec3 move, double half, double height) {
        return Wall.stopMovement(walls(), pos.subtract(getWallOffset(pos)), move, half, height);
    }

    public boolean hasCrossedWall(Vec3 a, Vec3 b, double height) {
        Vec3 offset = getWallOffset(a);
        Vec3 from = a.subtract(offset);
        Vec3 to = b.subtract(offset);
        return walls() != null && walls().stream().anyMatch(wall -> wall.hasCrossed(from, to, height));
    }

    public boolean isOutside(Vec3 pos, double least) {
        if (!closed()) return false;
        Vec3 here = pos.subtract(getWallOffset(pos));
        Vec3 landed = Vec3.atBottomCenterOf(arrival());
        return Wall.isInside(walls(), here) != Wall.isInside(walls(), landed.subtract(getWallOffset(landed)))
                && Wall.getDistance(walls(), here) >= least;
    }

    public boolean isStandingOnWall(Vec3 feet, double half) {
        Vec3 here = feet.subtract(getWallOffset(feet));
        return walls() != null && walls().stream().anyMatch(wall -> wall.isStandingOn(here, half));
    }

    public Vec3 getStandingPos(BlockPos pos) {
        double offset = layout.getOffset(pos);
        if (offset == 0) offset = Math.max(0, getBlockAt(pos).getCollisionShape(EmptyBlockGetter.INSTANCE, pos).max(Direction.Axis.Y));
        return Vec3.atBottomCenterOf(pos).add(0, offset, 0);
    }

    private BlockState getBlockAt(BlockPos pos) {
        return shape.getBlock(pos.getX() - x0, pos.getY() - y0, pos.getZ() - z0);
    }
}
