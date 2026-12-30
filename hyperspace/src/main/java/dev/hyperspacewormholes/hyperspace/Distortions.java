package dev.hyperspacewormholes.hyperspace;

import dev.hyperspacewormholes.wormholes.Wormholes;
import dev.hyperspacewormholes.wormholes.modes.HwModes;
import java.util.*;
import java.util.function.Predicate;
import java.util.stream.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.*;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.*;
import org.jetbrains.annotations.Nullable;

public class Distortions {
    public static final int USE_RANGE = 8;
    static final int WALL_HEIGHT = 3;
    private static final int MIN_DISTANCE = 64, MAX_DISTANCE = 160;
    private static final int NEARBY = 192;
    private static final int TRIES = 8;
    private static final int WALL_SEARCH_STEPS = 16;
    private static final int CHECK_RIFTS_EVERY = 100;
    private static final int FADE_TICKS = 100;
    private static final int TICKS_PER_MINUTE = 60 * 20;
    private static final int OLD_LIFETIME = 60 * TICKS_PER_MINUTE;
    private static final int[] TYPE_COUNT_WEIGHTS = {40, 40, 20};
    private static final double PLACE_RANGE = 6;
    private static final int PLACE_MAX_DROP = 4;
    private static final double REPLACE_DISTANCE = 4;
    private static final double USE_HEIGHT = 6;
    private static final double WALL_GAP = 0.3;
    private static final double RIFT_HEIGHT = 1.5;

    record Wall(BlockPos pos, Direction facing) {
        Vec3 normal() {
            return Vec3.atLowerCornerOf(facing.getNormal());
        }

        Vec3 base() {
            return Vec3.atBottomCenterOf(pos).add(normal().scale(WALL_GAP - 0.5));
        }
    }

    public static class Distortion {
        int x, y, z;
        int stars;
        // Facing up means the save broke and it has to go
        Direction facing = Direction.UP;
        long born;
        long endsAt;
        long poolSeed;
        List<String> types = new ArrayList<>();
        boolean fading;
        boolean hoopa;
        String legendary;
        String mega;
        final DistortionRift rift = new DistortionRift();
        private List<String> pokemon = List.of();
        private int pokemonReloadCount = -1;

        private Wall getWall() {
            return new Wall(new BlockPos(x, y, z), facing);
        }

        Vec3 base() {
            return getWall().base();
        }

        Vec3 normal() {
            return getWall().normal();
        }

        double distanceTo(Entity entity) {
            return Math.sqrt(distanceToSqr(entity.position()));
        }

        double distanceToSqr(Vec3 pos) {
            return Mth.square(pos.x - x - 0.5) + Mth.square(pos.z - z - 0.5);
        }

        List<String> getPokemon() {
            if (pokemonReloadCount == SpawnPool.getReloadCount()) return pokemon;
            pokemon = new ArrayList<>();
            if (!hoopa) {
                for (SpawnPool.Bucket bucket : SpawnPool.rollBuckets(stars, types, poolSeed)) {
                    for (SpawnEntry entry : bucket.entries()) pokemon.add(entry.withAspects());
                }
            }
            if (hoopa || legendary != null || mega != null) pokemon.add("");
            pokemonReloadCount = SpawnPool.getReloadCount();
            return pokemon;
        }

        CompoundTag save() {
            CompoundTag tag = new CompoundTag();
            tag.putInt("x", x);
            tag.putInt("y", y);
            tag.putInt("z", z);
            tag.putInt("stars", stars);
            tag.putString("facing", facing.getSerializedName());
            tag.putLong("born", born);
            tag.putLong("ends", endsAt);
            tag.put("types", types.stream().<Tag>map(StringTag::valueOf).collect(Collectors.toCollection(ListTag::new)));
            rift.save(tag);
            if (hoopa) tag.putBoolean("hoopa", true);
            if (legendary != null) tag.putString("legendary", legendary);
            if (mega != null) tag.putString("mega", mega);
            tag.putLong("poolSeed", poolSeed);
            return tag;
        }

        static Distortion load(CompoundTag tag) {
            Distortion distortion = new Distortion();
            distortion.x = tag.getInt("x");
            distortion.y = tag.getInt("y");
            distortion.z = tag.getInt("z");
            distortion.stars = tag.contains("stars") ? tag.getInt("stars") : 1;
            distortion.facing = Direction.CODEC.byName(tag.getString("facing"), Direction.UP);
            distortion.endsAt = tag.getLong("ends");
            distortion.born = tag.contains("born") ? tag.getLong("born") : distortion.endsAt - OLD_LIFETIME;
            for (Tag type : tag.getList("types", Tag.TAG_STRING)) distortion.types.add(type.getAsString());
            distortion.rift.load(tag);
            distortion.hoopa = tag.getBoolean("hoopa");
            if (tag.contains("legendary")) distortion.legendary = tag.getString("legendary");
            if (tag.contains("mega")) distortion.mega = tag.getString("mega");
            if (tag.contains("poolSeed")) {
                distortion.poolSeed = tag.getLong("poolSeed");
            } else {
                long pos = new BlockPos(distortion.x, distortion.y, distortion.z).asLong();
                distortion.poolSeed = RandomSource.create(pos ^ distortion.born).nextLong();
            }
            return distortion;
        }

        boolean spawnRift(ServerLevel level) {
            if (fading || !level.isPositionEntityTicking(BlockPos.containing(base()))) return false;
            return rift.spawnIfMissing(level, this);
        }

        void startFading(ServerLevel level) {
            fading = true;
            rift.end(level);
        }

        String describe(@Nullable ServerPlayer player, long now) {
            String text = DonutBoosts.getStarText(stars) + " " + String.join(" / ", types)
                    + " at " + x + " " + y + " " + z;
            if (player != null) text += ", " + Math.round(distanceTo(player)) + " blocks away";
            text += ", " + (endsAt - now) / TICKS_PER_MINUTE + "m left";
            if (legendary != null) text += ", legendary " + legendary;
            if (mega != null) text += ", Mega " + mega;
            if (hoopa) text += ", Hoopa Unbound";
            return text;
        }
    }

    public static void register() {
        Rift.register();
        ServerTickEvents.END_SERVER_TICK.register(Distortions::tick);
        Scenes.removeLeftovers("hyperspace_wormholes_distortion");
    }

    public static List<Distortion> all(MinecraftServer server) {
        return WorldData.get(server).distortions;
    }

    private static void tick(MinecraftServer server) {
        ServerLevel level = server.overworld();
        WorldData data = WorldData.get(server);
        long now = level.getGameTime();
        boolean checkRifts = server.getTickCount() % CHECK_RIFTS_EVERY == 0;
        List<ServerPlayer> players = level.getPlayers(player -> !player.isSpectator());
        removeMatching(level, distortion -> distortion.endsAt <= now || !distortion.facing.getAxis().isHorizontal());

        for (Distortion distortion : data.distortions) {
            boolean shouldFade = distortion.endsAt - now <= FADE_TICKS && !distortion.fading;
            if (!shouldFade && !checkRifts) continue;
            if (players.stream().noneMatch(player -> distortion.distanceTo(player) < NEARBY)) continue;
            if (shouldFade) distortion.startFading(level);
            if (checkRifts && distortion.spawnRift(level)) data.setDirty();
        }

        if (server.getTickCount() % 20 != 0) return;
        for (ServerPlayer player : players) refill(level, data, player, players);
    }

    private static int removeMatching(ServerLevel level, Predicate<Distortion> filter) {
        WorldData data = WorldData.get(level.getServer());
        List<Distortion> removed = data.distortions.stream().filter(filter).toList();
        if (removed.isEmpty()) return 0;
        for (Distortion distortion : removed) distortion.rift.remove(level);
        data.distortions.removeAll(removed);
        data.setDirty();
        return removed.size();
    }

    private static void refill(ServerLevel level, WorldData data, ServerPlayer player, List<ServerPlayer> players) {
        long nearby = data.distortions.stream().filter(distortion -> distortion.distanceTo(player) < NEARBY).count();
        if (nearby >= getMaxNearby(player)) return;

        RandomSource random = level.getRandom();
        for (int i = 0; i < TRIES; i++) {
            double angle = random.nextDouble() * Math.PI * 2;
            double distance = MIN_DISTANCE + random.nextDouble() * (MAX_DISTANCE - MIN_DISTANCE);
            int x = Mth.floor(player.getX() + Math.cos(angle) * distance);
            int z = Mth.floor(player.getZ() + Math.sin(angle) * distance);
            Wall wall = findWall(level, x, z, random);
            if (wall == null || !DistortionSpots.isAllowed(level, data, wall.pos, players)) continue;
            addDistortion(level, wall, rollStars(player, random), rollTypes(level, wall.pos, random));
            return;
        }
    }

    // Half as many in every second 256 block area
    private static int getMaxNearby(ServerPlayer player) {
        int max = player.server.getGameRules().getInt(Wormholes.MAX_DISTORTIONS_PER_PLAYER);
        if (((player.getBlockX() >> 8) + (player.getBlockZ() >> 8)) % 2 == 0) return (max + 1) / 2;
        return max;
    }

    private static @Nullable Wall findWall(ServerLevel level, int x, int z, RandomSource random) {
        for (Direction facing : Direction.Plane.HORIZONTAL.shuffledCopy(random)) {
            BlockPos pos = new BlockPos(x, DistortionSpots.getSurface(level, x, z), z);
            for (int step = 0; step < WALL_SEARCH_STEPS && pos.getY() != DistortionSpots.UNLOADED; step++) {
                BlockPos nextPos = pos.relative(facing.getOpposite());
                int groundY = DistortionSpots.getSurface(level, nextPos.getX(), nextPos.getZ());
                if (groundY >= pos.getY() + WALL_HEIGHT) {
                    if (level.isPositionEntityTicking(pos) && isWall(level, pos, facing)) return new Wall(pos, facing);
                    break;
                }
                pos = nextPos.atY(groundY);
            }
        }
        return null;
    }

    static boolean isWall(Level level, BlockPos pos, Direction facing) {
        if (!DistortionSpots.isFloor(level, pos)) return false;
        BlockPos back = pos.relative(facing.getOpposite());
        Direction side = facing.getClockWise();
        BlockPos topCorner = back.relative(side, 1).above(WALL_HEIGHT - 1);
        for (BlockPos wallPos : BlockPos.betweenClosed(back.relative(side, -1), topCorner)) {
            BlockState block = level.getBlockState(wallPos);
            if (block.is(BlockTags.LEAVES) || !block.isFaceSturdy(level, wallPos, facing)) return false;
        }
        return DistortionSpots.hasRoom(level, pos, facing);
    }

    private static int rollStars(ServerPlayer player, RandomSource random) {
        return pickWeighted(random, HwModes.distortionStarWeights(player)) + 1;
    }

    private static List<String> rollTypes(ServerLevel level, BlockPos pos, RandomSource random) {
        List<String> biomeTypes = new ArrayList<>(BiomeTypes.get(level.getBiome(pos)));
        Util.shuffle(biomeTypes, random);
        biomeTypes.retainAll(DonutBerries.TYPES);
        int count = pickWeighted(random, TYPE_COUNT_WEIGHTS) + 1;
        Set<String> types = new LinkedHashSet<>(biomeTypes.subList(0, Math.min(count, biomeTypes.size())));
        while (types.size() < count) types.add(Util.getRandom(DonutBerries.TYPES, random));
        return List.copyOf(types);
    }

    private static int pickWeighted(RandomSource random, int[] weights) {
        int roll = random.nextInt(IntStream.of(weights).sum());
        int index = 0;
        while (roll >= weights[index]) {
            roll -= weights[index];
            index++;
        }
        return index;
    }

    private static Distortion addDistortion(ServerLevel level, Wall wall, int stars, List<String> types) {
        Distortion distortion = new Distortion();
        distortion.x = wall.pos.getX();
        distortion.y = wall.pos.getY();
        distortion.z = wall.pos.getZ();
        distortion.facing = wall.facing;
        distortion.stars = stars;
        distortion.types.addAll(types);
        distortion.poolSeed = level.getRandom().nextLong();
        distortion.born = level.getGameTime();
        int minutes = level.getServer().getGameRules().getInt(Wormholes.DISTORTION_LIFE_TIME);
        distortion.endsAt = distortion.born + minutes * (long) TICKS_PER_MINUTE;
        WorldData data = WorldData.get(level.getServer());
        data.distortions.add(distortion);
        distortion.spawnRift(level);
        data.setDirty();
        return distortion;
    }

    public static @Nullable Distortion place(ServerPlayer player, int stars, List<String> types, String legendary, String mega,
                                             boolean hoopa) {
        ServerLevel level = player.serverLevel();
        if (!(player.pick(PLACE_RANGE, 1f, false) instanceof BlockHitResult hit)) return null;
        if (hit.getType() != HitResult.Type.BLOCK) return null;
        Direction facing = hit.getDirection();
        if (!facing.getAxis().isHorizontal()) return null;
        BlockPos pos = hit.getBlockPos().relative(facing);
        for (int i = 0; i < PLACE_MAX_DROP; i++) {
            if (level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP)) break;
            pos = pos.below();
        }
        if (!isWall(level, pos, facing)) return null;

        Vec3 middle = Vec3.atBottomCenterOf(pos);
        removeMatching(level, other -> other.distanceToSqr(middle) < REPLACE_DISTANCE * REPLACE_DISTANCE);
        RandomSource random = level.getRandom();
        if (stars <= 0) stars = rollStars(player, random);
        if (types.isEmpty()) types = rollTypes(level, pos, random);
        Distortion placed = addDistortion(level, new Wall(pos, facing), stars, types);
        placed.legendary = legendary;
        placed.mega = mega;
        placed.hoopa = hoopa;
        return placed;
    }

    public static int clear(ServerLevel level, Vec3 from, int radius) {
        return removeMatching(level, distortion -> distortion.distanceToSqr(from) <= (double) radius * radius);
    }

    public static @Nullable Distortion findInRange(ServerPlayer player) {
        if (!player.level().dimension().equals(Level.OVERWORLD)) return null;
        return findNearest(player, distortion ->
                distortion.distanceTo(player) <= USE_RANGE && Math.abs(player.getY() - distortion.y) <= USE_HEIGHT);
    }

    static @Nullable Distortion findNearest(ServerPlayer player) {
        return findNearest(player, distortion -> true);
    }

    private static @Nullable Distortion findNearest(ServerPlayer player, Predicate<Distortion> filter) {
        return all(player.server).stream().filter(distortion -> !distortion.fading).filter(filter)
                .min(Comparator.comparingDouble(distortion -> distortion.distanceTo(player))).orElse(null);
    }

    private static boolean canOpen(ServerPlayer player, Distortion distortion) {
        if (!Trips.ready(player.server)) return false;
        if (!Portals.grounded(player.level(), distortion.base())) return sendError(player, "ground");
        if (!Portals.fits(player.level(), distortion.base(), distortion.normal())) return sendError(player, "room");
        return true;
    }

    public static boolean open(ServerPlayer player, Distortion distortion, ItemStack donut) {
        if (distortion.hoopa) return splice(player, distortion);
        if (!canOpen(player, distortion)) return false;
        int seconds = DonutBoosts.getSeconds(donut, distortion.stars);
        boolean opened = Portals.open(player, donut, distortion.base(), distortion.normal(), distortion.stars, distortion.types,
                seconds, distortion.legendary, distortion.mega, false, false);
        if (!opened) return sendError(player, "full");
        removeUsed(player.serverLevel(), distortion);
        return true;
    }

    public static boolean splice(ServerPlayer player, Distortion distortion) {
        if (!canOpen(player, distortion)) return false;
        boolean hoopa = distortion.legendary == null && distortion.mega == null
                && DistortionSplicer.rollHoopa(player, distortion.hoopa);
        int seconds = DistortionSplicer.rollSeconds(player.getRandom());
        boolean opened = Portals.open(player, ItemStack.EMPTY, distortion.base(), distortion.normal(), distortion.stars,
                distortion.types, seconds, distortion.legendary, distortion.mega, true, hoopa);
        if (!opened) return sendError(player, "full");
        DistortionSplicer.updatePity(player, hoopa);
        removeUsed(player.serverLevel(), distortion);
        playSound(player.serverLevel(), distortion, SoundEvents.GLASS_BREAK, 0.6f);
        return true;
    }

    // The map already showed these Pokemon and Hyperspace has to have the same ones
    static long getPoolSeed(ServerLevel level, Vec3 base, RandomSource random) {
        if (level.dimension() == Level.OVERWORLD) {
            for (Distortion distortion : all(level.getServer())) {
                if (distortion.base().distanceToSqr(base) < 1.0E-4) return distortion.poolSeed;
            }
        }
        return random.nextLong();
    }

    private static void removeUsed(ServerLevel level, Distortion distortion) {
        removeMatching(level, other -> other == distortion);
        playSound(level, distortion, SoundEvents.AMETHYST_BLOCK_RESONATE, 0.8f);
    }

    private static void playSound(ServerLevel level, Distortion distortion, SoundEvent sound, float pitch) {
        Vec3 base = distortion.base();
        level.playSound(null, base.x, base.y + RIFT_HEIGHT, base.z, sound, SoundSource.BLOCKS, 1f, pitch);
    }

    private static boolean sendError(ServerPlayer player, String reason) {
        player.sendSystemMessage(Component.translatable("distortion.hyperspace_wormholes." + reason).withStyle(ChatFormatting.RED));
        return false;
    }

    public static void sendNoneNearby(ServerPlayer player) {
        sendError(player, "none_nearby");
    }

    static Component formatStars(int stars) {
        return Component.literal(DonutBoosts.getStarText(stars)).withStyle(ChatFormatting.GOLD);
    }

    static MutableComponent formatTypes(List<String> types) {
        return Component.empty().append(ComponentUtils.formatList(types, Component.literal(" / ").withStyle(ChatFormatting.GRAY),
                DonutBoosts::getTypeName));
    }
}
