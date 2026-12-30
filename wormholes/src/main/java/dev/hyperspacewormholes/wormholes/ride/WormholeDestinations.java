package dev.hyperspacewormholes.wormholes.ride;

import com.cobblemon.mod.common.api.pokemon.PokemonProperties;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import dev.hyperspacewormholes.wormholes.*;
import dev.hyperspacewormholes.wormholes.entity.WormholeEntity;
import dev.hyperspacewormholes.wormholes.modes.HwModes;
import dev.hyperspacewormholes.wormholes.world.Zone;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.util.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

public final class WormholeDestinations {
    public static final String STAYS_PUT = "hyperspace_wormholes.stays_put";
    static final double VISIT_LIGHT_YEARS = 5_000;
    private static final double END_CHANCE = 0.15;
    private static final double WILDS_CHANCE = 0.25;
    private static final double NEAR_SPAWN_RANGE = 64;
    private static final int MIN_DISTANCE = 64;
    private static final String WILDS_PREFIX = "ultra_wilds_";

    public record Plan(ResourceKey<Level> dimension, int x, int z, Direction dir, WormholeKind type, int rings, double lightYears,
                       @Nullable String pokemon) {
        public float yaw() {
            return (float) (Mth.atan2(-dir.getStepX(), dir.getStepZ()) * Mth.RAD_TO_DEG);
        }

        BlockPos offset(BlockPos from, int ahead, int side) {
            return from.relative(dir, ahead).relative(dir.getClockWise(), side);
        }
    }

    public record Arrival(ServerLevel level, Vec3 pos, float yaw, Plan plan) {}

    public static boolean staysPut(Entity entity) {
        if (!entity.getTags().contains(STAYS_PUT)) return false;
        return entity.level() instanceof ServerLevel level && UltraDimensions.isUltra(level);
    }

    public static List<String> getWorldNames() {
        List<String> ultraWorlds = UltraBeastWorlds.getAll().stream().map(world -> world.location().getPath()).sorted().toList();
        List<String> names = new ArrayList<>(ultraWorlds);
        names.addAll(getWildsNames());
        names.addAll(CustomWormholes.getWorlds().stream().map(world -> world.location().getPath()).toList());
        return names.stream().distinct().toList();
    }

    public static List<String> getWildsNames() {
        return UltraZones.WILDS.stream().map(world -> world.location().getPath().substring(WILDS_PREFIX.length())).toList();
    }

    public static boolean isWilds(ResourceKey<Level> world) {
        return UltraZones.WILDS.contains(world);
    }

    public static @Nullable ResourceKey<Level> findWorld(@Nullable String name) {
        for (ResourceKey<Level> world : UltraBeastWorlds.getAll()) {
            if (world.location().getPath().equals(name)) return world;
        }
        for (ResourceKey<Level> world : UltraZones.WILDS) {
            if (world.location().getPath().equals(WILDS_PREFIX + name)) return world;
        }
        for (ResourceKey<Level> world : CustomWormholes.getWorlds()) {
            if (world.location().getPath().equals(name)) return world;
        }
        return null;
    }

    public static WormholeKind getKind(ResourceKey<Level> world) {
        CustomWormhole custom = CustomWormholes.getLeadingTo(world);
        if (custom != null) return custom;
        if (isWilds(world)) return WormholeType.ofWilds(world);
        return WormholeType.WHITE;
    }

    public static void visit(ServerPlayer player, WormholeOrder order, HomePoint home) {
        if (player.server.getLevel(order.world()) == null) return;
        Plan plan = planOrder(player, order, player.position(), VISIT_LIGHT_YEARS);
        Arrival arrival = findLanding(player.server, plan, null);
        WormholeEntity exit = WormholeExits.openReturnWormhole(arrival, home, plan.type(), player);
        spawnWild(arrival, false, player, UltraWarpRide.travel(player, arrival, exit));
    }

    static Plan planOrder(ServerPlayer player, WormholeOrder order, Vec3 from, double lightYears) {
        ServerLevel level = getLevelOrOverworld(player.server, order.world());
        String pokemon = order.choosePokemon(player.server, player.getRandom(), player);
        return planAt(level, from, Direction.EAST, getKind(order.world()), order.rings(), lightYears, pokemon);
    }

    private static Plan planAt(ServerLevel level, Vec3 from, Direction dir, WormholeKind type, int rings, double lightYears,
                               @Nullable String pokemon) {
        BlockPos arrival = BlockPos.ZERO;
        if (UltraZones.isZone(level)) {
            Zone zone = UltraZones.getZone(level).getNearest(from.x, from.z);
            arrival = zone.arrival();
            dir = getFacing(zone.yaw());
        } else if (type instanceof CustomWormhole) {
            arrival = BlockPos.containing(from);
        }
        keepChunksLoaded(level, arrival.getX(), arrival.getZ());
        return new Plan(level.dimension(), arrival.getX(), arrival.getZ(), dir, type, rings, lightYears, pokemon);
    }

    static Arrival createArrival(ServerLevel level, Vec3 pos, float yaw) {
        Plan plan = new Plan(level.dimension(), Mth.floor(pos.x), Mth.floor(pos.z), getFacing(yaw), WormholeType.BLUE, 0, 0, null);
        return new Arrival(level, pos, yaw, plan);
    }

    private static Direction getFacing(float yaw) {
        return getDirection(-Mth.sin(yaw * Mth.DEG_TO_RAD), Mth.cos(yaw * Mth.DEG_TO_RAD));
    }

    private static Direction getDirection(double x, double z) {
        if (Math.abs(x) > Math.abs(z)) return x < 0 ? Direction.WEST : Direction.EAST;
        if (z < 0) return Direction.NORTH;
        return Direction.SOUTH;
    }

    static ServerLevel getLevelOrOverworld(MinecraftServer server, ResourceKey<Level> dimension) {
        ServerLevel level = server.getLevel(dimension);
        if (level != null) return level;
        return server.overworld();
    }

    static Plan plan(ServerPlayer player, WarpTunnel.Wormhole wormhole, long seed, double warpDistance, HomePoint start) {
        WormholeKind type = wormhole.type();
        ResourceKey<Level> dimension = pickDimension(wormhole, seed);
        String pokemon = null;
        if (type == WormholeType.WHITE) pokemon = pickUltraBeast(player, wormhole, seed);
        ResourceKey<Level> beastHome = getHome(pokemon);
        if (beastHome != null) dimension = beastHome;

        ServerLevel level = getLevelOrOverworld(player.server, dimension);
        double lightYears = WarpTunnel.getLightYears(warpDistance);
        if (UltraZones.isZone(level)) return planAt(level, start.pos(), Direction.EAST, type, wormhole.rings(), lightYears, pokemon);

        Vec3 origin = beastHome == null ? start.pos() : Vec3.ZERO;
        Direction dir = pickDirection(level, origin, beastHome != null, wormhole, seed);
        int distance = (int) Math.max(MIN_DISTANCE, Math.round(warpDistance));
        int x = clampToBorder(level, origin.x + dir.getStepX() * distance);
        int z = clampToBorder(level, origin.z + dir.getStepZ() * distance);
        keepChunksLoaded(level, x, z);
        return new Plan(level.dimension(), x, z, dir, type, wormhole.rings(), lightYears, pokemon);
    }

    // Every roll in here mixes its own number into the seed or they would all come out alike
    private static ResourceKey<Level> pickDimension(WarpTunnel.Wormhole wormhole, long seed) {
        if (wormhole.type() instanceof CustomWormhole custom) return custom.dimension();
        WormholeType type = (WormholeType) wormhole.type();
        Random wildsRandom = new Random(seed ^ (wormhole.index() * 0x9E3779B97F4A7C15L) ^ 0x3A1D5L);
        boolean gameColours = WormholeConfig.get().gameWormholeColours;
        if (gameColours && type.wildsWorld() != null) return type.wildsWorld();
        if (!gameColours && type.difficulty() > 0 && wildsRandom.nextDouble() < WILDS_CHANCE) {
            return UltraZones.WILDS.get(wildsRandom.nextInt(UltraZones.WILDS.size()));
        }

        if (type == WormholeType.WHITE) return Level.END;
        double endRoll = new Random(seed ^ (wormhole.index() * 0xC2B2AE3D27D4EB4FL)).nextDouble();
        boolean canBeEnd = type == WormholeType.GOLD || type == WormholeType.GREEN;
        if (canBeEnd && endRoll >= 1 - END_CHANCE) return Level.END;
        return Level.OVERWORLD;
    }

    private static Direction pickDirection(ServerLevel level, Vec3 origin, boolean anyDirection, WarpTunnel.Wormhole wormhole,
                                           long seed) {
        BlockPos spawn = level.getSharedSpawnPos();
        double awayX = origin.x - spawn.getX();
        double awayZ = origin.z - spawn.getZ();
        boolean nearSpawn = awayX * awayX + awayZ * awayZ < NEAR_SPAWN_RANGE * NEAR_SPAWN_RANGE;
        List<Direction> directions = new ArrayList<>();
        for (Direction direction : List.of(Direction.EAST, Direction.WEST, Direction.SOUTH, Direction.NORTH)) {
            boolean leadsAway = direction.getStepX() * awayX + direction.getStepZ() * awayZ > 0;
            if (anyDirection || nearSpawn || leadsAway) directions.add(direction);
        }
        int roll = Long.hashCode(seed * 31 + wormhole.index() * 0x9E3779B97F4A7C15L);
        return directions.get(Math.floorMod(roll, directions.size()));
    }

    private static @Nullable String pickUltraBeast(ServerPlayer player, WarpTunnel.Wormhole wormhole, long seed) {
        RandomSource random = RandomSource.create(seed ^ (wormhole.index() * 0x5851F42D4C957F2DL));
        int missed = player.getAttachedOrElse(Wormholes.WHITE_WITHOUT_NECROZMA, 0);
        int needed = GameplayConfig.get().necrozmaPity;
        String pokemon = null;
        if (needed > 0 && missed >= needed && !player.getAttachedOrElse(Wormholes.NECROZMA_BEATEN, false)) {
            pokemon = WormholePokemon.createUltraBeast("necrozma", random);
        }
        if (pokemon == null && WormholeConfig.get().gameWormholeColours) {
            pokemon = WormholePokemon.ultraBeastWorld(wormhole.rings(), random);
        } else if (pokemon == null) {
            pokemon = WormholePokemon.pick(WormholeType.WHITE, wormhole.rings(), random, player);
        }
        pokemon = HwModes.whiteDestination(player, pokemon, wormhole.rings(), random);
        player.setAttached(Wormholes.WHITE_WITHOUT_NECROZMA, getHome(pokemon) == Wormholes.ULTRA_MEGALOPOLIS ? 0 : missed + 1);
        return pokemon;
    }

    private static @Nullable ResourceKey<Level> getHome(@Nullable String pokemon) {
        if (pokemon == null) return null;
        return UltraBeasts.getHome(pokemon.split(" ")[0]);
    }

    static Plan planUncharted(MinecraftServer server, HomePoint start, double warpDistance, long seed) {
        ServerLevel level = getLevelOrOverworld(server, start.dimension() == Level.NETHER ? Level.OVERWORLD : start.dimension());
        double angle = new Random(seed ^ 0x5EEDFA11L).nextDouble() * Math.PI * 2;
        double dx = -Math.sin(angle);
        double dz = Math.cos(angle);
        double distance = Math.max(MIN_DISTANCE, warpDistance);
        int x = clampToBorder(level, start.pos().x + dx * distance);
        int z = clampToBorder(level, start.pos().z + dz * distance);
        keepChunksLoaded(level, x, z);
        return new Plan(level.dimension(), x, z, getDirection(dx, dz), WormholeType.GREEN, 0, 0, null);
    }

    private static int clampToBorder(ServerLevel level, double coordinate) {
        double limit = level.getWorldBorder().getSize() / 2 - LandingGround.SEARCH_RANGE - 32;
        return (int) Mth.clamp(Math.round(coordinate), -limit, limit);
    }

    private static void keepChunksLoaded(ServerLevel level, int x, int z) {
        BlockPos pos = new BlockPos(x, 64, z);
        level.getChunkSource().addRegionTicket(TicketType.PORTAL, new ChunkPos(pos), 3, pos);
    }

    static Arrival findLanding(MinecraftServer server, Plan plan, @Nullable FlatLandingSearch search) {
        ServerLevel level = getLevelOrOverworld(server, plan.dimension());
        if (UltraZones.isZone(level)) {
            Zone zone = UltraZones.getZone(level).getNearest(plan.x(), plan.z());
            return new Arrival(level, Vec3.atBottomCenterOf(zone.arrival()), zone.yaw(), plan);
        }
        BlockPos feet = null;
        if (search != null) feet = search.getResult();
        if (feet == null) feet = LandingGround.find(level, plan);
        return LandingClearing.clear(new Arrival(level, Vec3.atBottomCenterOf(feet), plan.yaw(), plan));
    }

    static void spawnWild(Arrival arrival, boolean rainbow, ServerPlayer player, List<ServerPlayer> passengers) {
        ServerLevel level = arrival.level();
        Plan plan = arrival.plan();
        Zone zone = UltraZones.getZone(level);
        if (zone != null) zone = zone.getNearest(arrival.pos().x, arrival.pos().z);
        HwModes.arrived(player, passengers);
        if (level.dimension() == Wormholes.ULTRA_MEGALOPOLIS) {
            NecrozmaFight.startFight(level, zone, arrival.pos(), plan.pokemon());
            return;
        }
        String properties = choosePokemon(level, plan, player);
        if (properties == null) return;
        boolean ultra = UltraDimensions.isUltra(level);
        List<ServerPlayer> owners = new ArrayList<>(List.of(player));
        for (ServerPlayer passenger : passengers) {
            if (ultra && !passenger.isSpectator() && HwModes.getsOwnCopy(player, passenger, properties)) owners.add(passenger);
        }

        PokemonProperties parsed = PokemonEntry.parseProperties(properties);
        boolean alpha = level.getRandom().nextFloat() < WormholePokemon.getAlphaChance(plan.rings()) && parsed.isAlpha() == null;
        for (ServerPlayer owner : owners) {
            try {
                PokemonEntity entity = PokemonProperties.Companion.parse(properties).createEntity(level);
                if (!HwModes.shinyAllowed(owner, properties)) entity.getPokemon().setShiny(false);
                entity.addTag(HwModes.FROM_WORMHOLE);
                if (ultra) {
                    OwnEncounters.setOwner(entity, owner.getUUID());
                    if (!isWilds(level.dimension())) UltraStays.startNewVisit(level, owner.getUUID());
                }
                if (parsed.getScaleModifier() == null) WormholePokemon.ensureAverageSize(entity.getPokemon());
                WildPlacement.place(arrival, rainbow, zone, alpha, entity);
            } catch (RuntimeException e) {
                Wormholes.LOGGER.error("Couldn't spawn the wormhole Pokémon '{}'", properties, e);
            }
        }
    }

    private static @Nullable String choosePokemon(ServerLevel level, Plan plan, ServerPlayer player) {
        if (plan.pokemon() != null) return plan.pokemon();
        WormholeType type = WormholeType.GREEN;
        if (plan.type() instanceof WormholeType ours) type = ours;
        if (plan.type() instanceof CustomWormhole custom) {
            if (custom.pokemon() != null) return WormholePokemon.pickFrom(custom.pokemon(), plan.rings(), level.getRandom(), player);
            String beast = UltraBeastWorlds.pickBeast(level.dimension(), level.getRandom());
            if (beast != null) return beast;
        }
        if (isWilds(level.dimension())) {
            return WormholePokemon.pickForWilds(level.getServer(), level.dimension(), type, plan.rings(), plan.lightYears(),
                    level.getRandom(), player);
        }
        if (UltraZones.isZone(level)) return null;
        return WormholePokemon.pick(HwModes.wormholeType(player, type), plan.rings(), level.getRandom(), player);
    }
}
