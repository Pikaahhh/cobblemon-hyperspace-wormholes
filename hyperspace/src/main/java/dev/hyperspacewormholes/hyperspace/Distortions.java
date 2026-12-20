package dev.hyperspacewormholes.hyperspace;

import dev.hyperspacewormholes.wormholes.Wormholes;
import dev.hyperspacewormholes.wormholes.modes.HwModes;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

/**
 * Spatial distortions, the Legends Z-A way into Hyperspace. One or two hang around every player in the Overworld, 64 to
 * 160 blocks away, always out on the surface at or above sea level and flat against a wall (a cliff, hillside or building face at least 3x3 with a clear 3x3
 * space in front), each with a 1 to 5 star rank and one to three types from its biome, lasting the
 * distortionLifeTime gamerule's minutes while new ones form. Star odds follow the player's mode
 * (HwModes.distortionStarWeights).
 * A Rift is drawn flat on its wall in pixel art, with its name, stars and types as a label that RiftRenderer draws just
 * above it; stir() makes it throb while Hoopa charges up.
 * Feeding Hoopa a donut there opens a portal to a Hyperspace of that rank and types, the donut's calories buying the
 * time; a Distortion Splicer splices it open instead (see DistortionSplicer). Saved with the world; nothing is placed
 * in the terrain.
 */
public class Distortions {
    public static final int REACH = 8;
    private static final int TAKES_TURNS = 8;
    private static final int MIN_DISTANCE = 64;
    private static final int MAX_DISTANCE = 160;
    private static final int AROUND = 192;
    private static final int SPACING = 48;
    private static final int KEEP_CLEAR = 32;
    private static final long LIVED_IN = 60 * 60 * 20;
    private static final int TRIES = 8;
    private static final int WALL_SEARCH = 16;
    private static final int SURROUND = 24;
    private static final int SUNK = 8;
    private static final int WALL_HEIGHT = 3;
    private static final double PLACE_REACH = 6;
    private static final double WALL_GAP = 0.3;
    /** How long distortions saved without a born time were made for. */
    private static final long OLD_LIFETIME = 60 * 60 * 20;
    private static final int FADE = 100;
    private static final int[] TYPE_COUNT_WEIGHTS = {40, 40, 20};
    private static final double RIFT_HEIGHT = 1.5;
    private static final String TAG = "hyperspace_wormholes_distortion";

    private record Wall(BlockPos spot, Direction facing) {
    }

    public static class Distortion {
        int x, y, z, stars;
        Direction facing;
        long born, ends;
        List<String> types = new ArrayList<>();
        UUID rift, label;
        boolean fading, hoopa;
        String legendary, mega;
        /** Picks the wild Pokemon behind it (WorldData.Trip.poolSeed). Set when it forms, so the maps can show them. */
        long poolSeed;
        private List<String> pokemon;
        private int pokemonLoad;

        Vec3 base() {
            return new Vec3(x + 0.5, y, z + 0.5).add(normal().scale(WALL_GAP - 0.5));
        }

        Vec3 normal() {
            return new Vec3(facing.getStepX(), 0, facing.getStepZ());
        }

        double distance(Entity entity) {
            return Math.sqrt(Mth.square(entity.getX() - x - 0.5) + Mth.square(entity.getZ() - z - 0.5));
        }

        /** The wild Pokemon behind it for the maps, common to rare. A Legendary, Mega or Hoopa is "", as the maps don't name it. */
        List<String> pokemon() {
            if (pokemon != null && pokemonLoad == Spawns.loads()) return pokemon;
            List<String> found = new ArrayList<>();
            if (!hoopa) Spawns.roll(stars, types, poolSeed).forEach(bucket -> bucket.forEach(listed -> found.add(listed.shown())));
            if (hoopa || legendary != null || mega != null) found.add("");
            pokemon = List.copyOf(found);
            pokemonLoad = Spawns.loads();
            return pokemon;
        }

        CompoundTag save() {
            CompoundTag t = new CompoundTag();
            t.putInt("x", x);
            t.putInt("y", y);
            t.putInt("z", z);
            t.putInt("stars", stars);
            if (facing != null) t.putString("facing", facing.getSerializedName());
            t.putLong("born", born);
            t.putLong("ends", ends);
            ListTag list = new ListTag();
            for (String type : types) list.add(StringTag.valueOf(type));
            t.put("types", list);
            if (rift != null) t.putUUID("rift", rift);
            if (hoopa) t.putBoolean("hoopa", true);
            if (legendary != null) t.putString("legendary", legendary);
            if (mega != null) t.putString("mega", mega);
            t.putLong("poolSeed", poolSeed);
            return t;
        }

        static Distortion load(CompoundTag t) {
            Distortion distortion = new Distortion();
            distortion.x = t.getInt("x");
            distortion.y = t.getInt("y");
            distortion.z = t.getInt("z");
            distortion.stars = t.contains("stars") ? t.getInt("stars") : 1;
            distortion.facing = Direction.byName(t.getString("facing"));
            distortion.ends = t.getLong("ends");
            distortion.born = t.contains("born") ? t.getLong("born") : distortion.ends - OLD_LIFETIME;
            ListTag list = t.getList("types", Tag.TAG_STRING);
            for (int i = 0; i < list.size(); i++) distortion.types.add(list.getString(i));
            distortion.rift = t.hasUUID("rift") ? t.getUUID("rift") : null;
            distortion.label = t.hasUUID("label") ? t.getUUID("label") : null;
            distortion.hoopa = t.getBoolean("hoopa");
            distortion.legendary = t.contains("legendary") ? t.getString("legendary") : null;
            distortion.mega = t.contains("mega") ? t.getString("mega") : null;
            // older saves have no seed, so work out one that stays the same
            distortion.poolSeed = t.contains("poolSeed") ? t.getLong("poolSeed")
                    : RandomSource.create(new BlockPos(distortion.x, distortion.y, distortion.z).asLong() ^ distortion.born).nextLong();
            return distortion;
        }
    }

    public static void register() {
        Rift.register();
        ServerTickEvents.END_SERVER_TICK.register(Distortions::tick);
        ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
            if (entity.getTags().contains(TAG)) entity.discard();
        });
    }

    private static void tick(MinecraftServer server) {
        ServerLevel level = server.overworld();
        WorldData data = WorldData.get(server);
        long now = level.getGameTime();
        boolean reshow = server.getTickCount() % 100 == 0, fill = server.getTickCount() % 20 == 0;
        List<ServerPlayer> players = null;

        Iterator<Distortion> it = data.distortions.iterator();
        while (it.hasNext()) {
            Distortion distortion = it.next();
            long left = distortion.ends - now;
            if (left <= 0 || distortion.facing == null || !distortion.facing.getAxis().isHorizontal()) {
                hide(level, distortion);
                it.remove();
                data.setDirty();
                continue;
            }
            boolean fades = left <= FADE && !distortion.fading;
            if (!fades && !reshow) continue;
            if (players == null) players = playing(level);
            if (!watched(distortion, players)) continue;
            if (fades) fade(level, distortion);
            if (reshow && show(level, distortion)) data.setDirty();
        }

        if (fill) {
            if (players == null) players = playing(level);
            for (ServerPlayer player : players) refill(level, data, player, players);
        }
    }

    private static List<ServerPlayer> playing(ServerLevel level) {
        List<ServerPlayer> players = new ArrayList<>();
        for (ServerPlayer player : level.players()) if (!player.isSpectator()) players.add(player);
        return players;
    }

    private static boolean watched(Distortion distortion, List<ServerPlayer> players) {
        for (ServerPlayer player : players) if (distortion.distance(player) < AROUND) return true;
        return false;
    }

    /** How many distortions this player wants around: one or two, by a checkerboard of the map. */
    private static int wanted(ServerPlayer player) {
        int most = player.server.getGameRules().getInt(Wormholes.MAX_DISTORTIONS_PER_PLAYER);
        return ((player.getBlockX() >> TAKES_TURNS) + (player.getBlockZ() >> TAKES_TURNS) & 1) == 0 ? (most + 1) / 2 : most;
    }

    private static void refill(ServerLevel level, WorldData data, ServerPlayer player, List<ServerPlayer> players) {
        int around = 0;
        for (Distortion distortion : data.distortions) if (distortion.distance(player) < AROUND) around++;
        if (around >= wanted(player)) return;
        RandomSource random = level.getRandom();
        for (int i = 0; i < TRIES; i++) {
            double angle = random.nextDouble() * Math.PI * 2;
            double distance = MIN_DISTANCE + random.nextDouble() * (MAX_DISTANCE - MIN_DISTANCE);
            Wall wall = findWall(level, Mth.floor(player.getX() + Math.cos(angle) * distance),
                    Mth.floor(player.getZ() + Math.sin(angle) * distance), random);
            if (wall == null || !onSurface(level, wall.spot()) || crowded(data, wall.spot(), players) || nearBase(level, wall.spot())) continue;
            add(level, wall, rollStars(player, random), rollTypes(level, wall.spot(), random));
            return;
        }
    }

    private static Wall findWall(ServerLevel level, int x, int z, RandomSource random) {
        List<Direction> sides = new ArrayList<>(Direction.Plane.HORIZONTAL.stream().toList());
        Util.shuffle(sides, random);
        for (Direction facing : sides) {
            int wx = x, wz = z;
            Integer ground = surface(level, wx, wz);
            for (int step = 0; ground != null && step < WALL_SEARCH; step++) {
                int nx = wx - facing.getStepX(), nz = wz - facing.getStepZ();
                Integer next = surface(level, nx, nz);
                if (next != null && next >= ground + WALL_HEIGHT) {
                    BlockPos spot = new BlockPos(wx, ground, wz);
                    if (level.isPositionEntityTicking(spot) && isWall(level, spot, facing)) return new Wall(spot, facing);
                    break;
                }
                wx = nx;
                wz = nz;
                ground = next;
            }
        }
        return null;
    }

    /**
     * Natural distortions only form out on the surface at or above sea level, never down a ravine, sinkhole or quarry:
     * the Hyperspace island is copied from the spot's height, so one far below the land around it would become a pillar
     * down to the bottom of the world. The spot's ground may sit at most SUNK below the middle of the ground heights
     * round it (SURROUND blocks out).
     */
    private static boolean onSurface(ServerLevel level, BlockPos spot) {
        if (spot.getY() < level.getSeaLevel()) return false;
        List<Integer> heights = new ArrayList<>();
        for (int k = 0; k < 16; k++) {
            double angle = k * Math.PI / 8;
            int reach = k % 2 == 0 ? SURROUND : SURROUND / 2;
            Integer height = surface(level, spot.getX() + Mth.floor(Math.cos(angle) * reach), spot.getZ() + Mth.floor(Math.sin(angle) * reach));
            if (height == null) return false;
            heights.add(height);
        }
        heights.sort(null);
        return spot.getY() >= heights.get(heights.size() / 2) - SUNK;
    }

    private static Integer surface(ServerLevel level, int x, int z) {
        return level.hasChunkAt(x, z) ? level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) : null;
    }

    private static boolean isWall(ServerLevel level, BlockPos spot, Direction facing) {
        BlockPos below = spot.below();
        BlockState floor = level.getBlockState(below);
        if (!floor.getFluidState().isEmpty() || floor.is(BlockTags.LEAVES) || !floor.isFaceSturdy(level, below, Direction.UP)) return false;
        Direction side = facing.getClockWise();
        for (int across = -1; across <= 1; across++) {
            for (int up = 0; up < WALL_HEIGHT; up++) {
                BlockPos back = spot.relative(side, across).above(up).relative(facing.getOpposite());
                BlockState block = level.getBlockState(back);
                if (block.is(BlockTags.LEAVES) || !block.isFaceSturdy(level, back, facing)) return false;
            }
        }
        AABB room = AABB.encapsulatingFullBlocks(spot.relative(side, -1),
                spot.relative(side, 1).relative(facing).above(WALL_HEIGHT - 1)).deflate(1.0E-3);
        return level.noCollision(room) && !level.containsAnyLiquid(room);
    }

    private static boolean crowded(WorldData data, BlockPos spot, List<ServerPlayer> players) {
        for (Distortion other : data.distortions) {
            if (Mth.square(other.x - spot.getX()) + Mth.square(other.z - spot.getZ()) < SPACING * SPACING) return true;
        }
        for (ServerPlayer player : players) {
            if (player.distanceToSqr(Vec3.atBottomCenterOf(spot)) < KEEP_CLEAR * KEEP_CLEAR) return true;
        }
        return false;
    }

    /** Near where an online player respawns, or in a chunk players have spent an hour around (the distortionAvoidBases gamerule). */
    private static boolean nearBase(ServerLevel level, BlockPos spot) {
        GameRules rules = level.getServer().getGameRules();
        if (!rules.getBoolean(Wormholes.DISTORTION_AVOID_BASES)) return false;
        int distance = rules.getInt(Wormholes.DISTORTION_BASE_DISTANCE);
        if (level.getChunk(spot).getInhabitedTime() >= LIVED_IN) return true;
        for (ServerPlayer player : level.getServer().getPlayerList().getPlayers()) {
            BlockPos home = player.getRespawnPosition();
            if (home == null || player.getRespawnDimension() != level.dimension()) continue;
            if (Mth.square(home.getX() - spot.getX()) + Mth.square(home.getZ() - spot.getZ()) < Mth.square(distance)) return true;
        }
        return false;
    }

    private static int rollStars(ServerPlayer player, RandomSource random) {
        return pick(random, HwModes.distortionStarWeights(player)) + 1;
    }

    private static List<String> rollTypes(ServerLevel level, BlockPos spot, RandomSource random) {
        List<String> biome = new ArrayList<>(Zones.types(level.getBiome(spot)));
        Util.shuffle(biome, random);
        int count = pick(random, TYPE_COUNT_WEIGHTS) + 1;
        List<String> types = new ArrayList<>();
        for (String type : biome) if (types.size() < count && DonutBoosts.TYPES.contains(type)) types.add(type);
        while (types.size() < count) {
            String type = DonutBoosts.TYPES.get(random.nextInt(DonutBoosts.TYPES.size()));
            if (!types.contains(type)) types.add(type);
        }
        return types;
    }

    private static int pick(RandomSource random, int[] weights) {
        int total = 0;
        for (int weight : weights) total += weight;
        int roll = random.nextInt(total);
        for (int i = 0; i < weights.length; i++) {
            roll -= weights[i];
            if (roll < 0) return i;
        }
        return weights.length - 1;
    }

    private static Distortion add(ServerLevel level, Wall wall, int stars, List<String> types) {
        Distortion distortion = new Distortion();
        distortion.x = wall.spot().getX();
        distortion.y = wall.spot().getY();
        distortion.z = wall.spot().getZ();
        distortion.facing = wall.facing();
        distortion.stars = stars;
        distortion.types = new ArrayList<>(types);
        distortion.poolSeed = level.getRandom().nextLong();
        distortion.born = level.getGameTime();
        distortion.ends = distortion.born + level.getServer().getGameRules().getInt(Wormholes.DISTORTION_LIFE_TIME) * 1200L;
        WorldData data = WorldData.get(level.getServer());
        data.distortions.add(distortion);
        show(level, distortion);
        data.setDirty();
        return distortion;
    }

    /** Where you're looking, with a Pokemon or the Hoopa event waiting behind it if asked: /hyperspace createDistortion. */
    public static Distortion place(ServerPlayer player, int stars, List<String> types, String legendary, String mega, boolean hoopa) {
        ServerLevel level = player.serverLevel();
        if (!(player.pick(PLACE_REACH, 1f, false) instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK
                || !hit.getDirection().getAxis().isHorizontal()) {
            return null;
        }
        Direction facing = hit.getDirection();
        BlockPos spot = hit.getBlockPos().relative(facing);
        for (int i = 0; i < 4 && !level.getBlockState(spot.below()).isFaceSturdy(level, spot.below(), Direction.UP); i++) spot = spot.below();
        if (!isWall(level, spot, facing)) return null;
        Wall wall = new Wall(spot, facing);
        WorldData data = WorldData.get(level.getServer());
        data.distortions.removeIf(other -> {
            if (Mth.square(other.x - wall.spot().getX()) + Mth.square(other.z - wall.spot().getZ()) >= 16) return false;
            hide(level, other);
            return true;
        });
        RandomSource random = level.getRandom();
        Distortion placed = add(level, wall, stars > 0 ? stars : rollStars(player, random), types.isEmpty() ? rollTypes(level, wall.spot(), random) : types);
        placed.legendary = legendary;
        placed.mega = mega;
        placed.hoopa = hoopa;
        return placed;
    }

    public static List<Distortion> all(MinecraftServer server) {
        return WorldData.get(server).distortions;
    }

    /** Takes away every distortion within this many blocks of here, and says how many went. */
    public static int clear(ServerLevel level, Vec3 from, int radius) {
        WorldData data = WorldData.get(level.getServer());
        int before = data.distortions.size();
        data.distortions.removeIf(distortion -> {
            if (Mth.square(distortion.x + 0.5 - from.x) + Mth.square(distortion.z + 0.5 - from.z) > (double) radius * radius) return false;
            hide(level, distortion);
            return true;
        });
        data.setDirty();
        return before - data.distortions.size();
    }

    private static boolean show(ServerLevel level, Distortion distortion) {
        if (distortion.fading || !level.isPositionEntityTicking(BlockPos.containing(distortion.base()))) return false;
        boolean changed = dropLabel(level, distortion);
        if (distortion.rift == null || !(level.getEntity(distortion.rift) instanceof Rift)) {
            distortion.rift = Rift.distortion(level, distortion.base(), distortion.normal(), distortion.born,
                    Component.translatable("distortion.hyperspace_wormholes.label", stars(distortion.stars))
                            .withStyle(ChatFormatting.LIGHT_PURPLE).append("\n").append(typeList(distortion.types))).getUUID();
            changed = true;
        }
        return changed;
    }

    private static boolean dropLabel(ServerLevel level, Distortion distortion) {
        if (distortion.label == null) return false;
        Entity label = level.getEntity(distortion.label);
        if (label != null) label.discard();
        distortion.label = null;
        return true;
    }

    private static void fade(ServerLevel level, Distortion distortion) {
        distortion.fading = true;
        if (distortion.rift != null && level.getEntity(distortion.rift) instanceof Rift rift) rift.end();
        dropLabel(level, distortion);
    }

    private static void hide(ServerLevel level, Distortion distortion) {
        Entity rift = distortion.rift == null ? null : level.getEntity(distortion.rift);
        if (rift != null) rift.discard();
        dropLabel(level, distortion);
    }

    public static void stir(ServerLevel level, Distortion distortion) {
        if (distortion.rift != null && level.getEntity(distortion.rift) instanceof Rift rift) rift.stir();
    }

    public static Distortion near(ServerPlayer player) {
        if (!player.level().dimension().equals(Level.OVERWORLD)) return null;
        Distortion best = null;
        double bestDistance = REACH;
        for (Distortion distortion : WorldData.get(player.server).distortions) {
            double distance = distortion.distance(player);
            if (distortion.fading || distortion.facing == null || distance > bestDistance || Math.abs(player.getY() - distortion.y) > 6) continue;
            best = distortion;
            bestDistance = distance;
        }
        return best;
    }

    static Distortion nearest(ServerPlayer player) {
        Distortion best = null;
        for (Distortion distortion : WorldData.get(player.server).distortions) {
            if (!distortion.fading && distortion.facing != null && (best == null || distortion.distance(player) < best.distance(player))) best = distortion;
        }
        return best;
    }

    public static boolean open(ServerPlayer player, Distortion distortion, ItemStack stack) {
        if (distortion.hoopa) return splice(player, distortion, true);
        ServerLevel level = player.serverLevel();
        if (!Trips.ready(level.getServer())) return false;
        Vec3 base = distortion.base();
        Vec3 normal = distortion.normal();
        if (!Portals.grounded(level, base)) return fail(player, "ground");
        if (!Portals.fits(level, base, normal)) return fail(player, "room");
        int seconds = DonutBoosts.seconds(stack, distortion.stars);
        if (!Portals.open(player, stack, base, normal, distortion.stars, distortion.types, seconds, distortion.legendary, distortion.mega)) {
            return fail(player, "full");
        }

        used(level, distortion);
        return true;
    }

    public static boolean splice(ServerPlayer player, Distortion distortion, boolean forceHoopa) {
        ServerLevel level = player.serverLevel();
        if (!Trips.ready(level.getServer())) return false;
        Vec3 base = distortion.base();
        Vec3 normal = distortion.normal();
        if (!Portals.grounded(level, base)) return fail(player, "ground");
        if (!Portals.fits(level, base, normal)) return fail(player, "room");
        boolean hoopa = distortion.legendary == null && distortion.mega == null && DistortionSplicer.rollHoopa(player, forceHoopa || distortion.hoopa);
        int seconds = DistortionSplicer.seconds(player.getRandom());
        if (!Portals.splice(player, base, normal, distortion.stars, distortion.types, seconds, hoopa, distortion.legendary, distortion.mega)) {
            return fail(player, "full");
        }

        DistortionSplicer.counted(player, hoopa);
        used(level, distortion);
        level.playSound(null, base.x, base.y + RIFT_HEIGHT, base.z, SoundEvents.GLASS_BREAK, SoundSource.BLOCKS, 1f, 0.6f);
        return true;
    }

    /** The pool seed of the distortion a portal opens from, or a new one for a portal opened elsewhere. */
    static long poolSeed(ServerLevel level, Vec3 base, RandomSource random) {
        if (level.dimension() == Level.OVERWORLD) {
            for (Distortion distortion : WorldData.get(level.getServer()).distortions) {
                if (distortion.facing != null && distortion.base().distanceToSqr(base) < 1.0E-4) return distortion.poolSeed;
            }
        }
        return random.nextLong();
    }

    private static void used(ServerLevel level, Distortion distortion) {
        WorldData data = WorldData.get(level.getServer());
        hide(level, distortion);
        data.distortions.remove(distortion);
        data.setDirty();
        Vec3 base = distortion.base();
        level.playSound(null, base.x, base.y + RIFT_HEIGHT, base.z, SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.BLOCKS, 1f, 0.8f);
    }

    private static boolean fail(ServerPlayer player, String why) {
        player.sendSystemMessage(Component.translatable("distortion.hyperspace_wormholes." + why).withStyle(ChatFormatting.RED));
        return false;
    }

    /** The only message a refused Hoopa or splicer gives, whatever is out there, so the player is never told where a distortion is. */
    public static void noneNearby(ServerPlayer player) {
        player.sendSystemMessage(Component.translatable("distortion.hyperspace_wormholes.none_nearby").withStyle(ChatFormatting.RED));
    }

    static Component stars(int stars) {
        return Component.literal(DonutBoosts.starText(stars)).withStyle(ChatFormatting.GOLD);
    }

    static MutableComponent typeList(List<String> types) {
        MutableComponent line = Component.empty();
        for (int i = 0; i < types.size(); i++) {
            if (i > 0) line.append(Component.literal(" / ").withStyle(ChatFormatting.GRAY));
            line.append(DonutBoosts.typeName(types.get(i)));
        }
        return line;
    }

    static String time(int seconds) {
        return seconds / 60 + "m " + String.format("%02d", seconds % 60) + "s";
    }

    public static String describe(Distortion distortion, ServerPlayer player, long now) {
        long minutes = (distortion.ends - now) / 1200;
        return DonutBoosts.starText(distortion.stars) + " " + String.join(" / ", distortion.types) + " at " + distortion.x + " "
                + distortion.y + " " + distortion.z + (player == null ? "" : ", " + Math.round(distortion.distance(player)) + " blocks away")
                + ", " + minutes + "m left" + (distortion.legendary != null ? ", legendary " + distortion.legendary : "")
                + (distortion.mega != null ? ", Mega " + distortion.mega : "") + (distortion.hoopa ? ", Hoopa Unbound" : "");
    }
}
