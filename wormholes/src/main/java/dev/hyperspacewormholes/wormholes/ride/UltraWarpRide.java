package dev.hyperspacewormholes.wormholes.ride;

import com.cobblemon.mod.common.Cobblemon;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.cobblemon.mod.common.pokemon.Pokemon;
import dev.hyperspacewormholes.wormholes.*;
import dev.hyperspacewormholes.wormholes.compat.WaystoneLinks;
import dev.hyperspacewormholes.wormholes.entity.WormholeEntity;
import dev.hyperspacewormholes.wormholes.network.*;
import dev.hyperspacewormholes.wormholes.ride.WormholeDestinations.Arrival;
import java.util.*;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

public final class UltraWarpRide {
    private static final int ENTRY_GAP_TICKS = 40;
    private static final int STRAY_GRACE_TICKS = 20;
    private static final int REENTRY_COOLDOWN_TICKS = 100;
    private static final int UNCHARTED_EXIT_TICKS = 60;
    private static final double ANCHOR_SPACING = 2048;
    private static final double ANCHOR_Y = 100;

    private static final Map<UUID, RideSession> SESSIONS = new HashMap<>();
    private static final Map<UUID, UUID> DRIVER_OF = new HashMap<>();
    private static final Map<UUID, Integer> STRAY_TICKS = new HashMap<>();
    private static final Map<UUID, Integer> ENTERED_AT = new HashMap<>();
    private static final Map<UUID, Long> COOLDOWN_UNTIL = new HashMap<>();
    private static final BitSet USED_SLOTS = new BitSet();

    public static boolean isRiding(ServerPlayer player) {
        return SESSIONS.containsKey(player.getUUID()) || DRIVER_OF.containsKey(player.getUUID());
    }

    public static boolean mayFloat(ServerPlayer player) {
        return RideEntries.isEntering(player) || UltraWarpRules.isPinned(player)
                || UltraWarpRules.isPinned(player.getRootVehicle()) || isRiding(player);
    }

    static boolean isDriving(ServerPlayer player) {
        return player.getVehicle() == null || player.getVehicle().getControllingPassenger() == player;
    }

    private static boolean isOnAllowedMount(ServerPlayer player) {
        Pokemon ridden = Mounts.getMountedPokemon(player.getVehicle());
        return ridden != null && Mounts.isAllowedMount(ridden);
    }

    static List<ServerPlayer> getPassengers(ServerPlayer player) {
        List<ServerPlayer> passengers = new ArrayList<>();
        RideSession session = SESSIONS.get(player.getUUID());
        if (session != null) {
            for (UUID id : session.passengers) {
                ServerPlayer passenger = player.server.getPlayerList().getPlayer(id);
                if (passenger != null && passenger.isAlive()) passengers.add(passenger);
            }
        } else if (isDriving(player) && player.isPassenger()) {
            for (Entity rider : player.getVehicle().getPassengers()) {
                if (rider instanceof ServerPlayer passenger && passenger != player && passenger.isAlive()) passengers.add(passenger);
            }
        }
        return passengers;
    }

    static List<ServerPlayer> getRiders(ServerPlayer player) {
        List<ServerPlayer> riders = new ArrayList<>(List.of(player));
        riders.addAll(getPassengers(player));
        return riders;
    }

    public static boolean canEnter(ServerPlayer player, boolean commanded) {
        int enteredAt = ENTERED_AT.getOrDefault(player.getUUID(), -ENTRY_GAP_TICKS);
        boolean justEntered = player.server.getTickCount() - enteredAt < ENTRY_GAP_TICKS;
        boolean onCooldown = player.serverLevel().getGameTime() < COOLDOWN_UNTIL.getOrDefault(player.getUUID(), 0L);
        if (isRiding(player) || justEntered || RiderArrival.isEmerging(player) || onCooldown) return false;
        if (UltraWarpRules.inWarp(player) || UltraWarpRules.inHyperspace(player) || !isDriving(player)) return false;
        if (commanded) return true;
        if (RunCooldown.warnIfActive(player)) return false;
        return !WormholeConfig.get().requireMount || isOnAllowedMount(player);
    }

    public static boolean canUseWayHome(ServerPlayer player, WormholeEntity wormhole) {
        if (RiderArrival.isEmerging(player) || !isDriving(player)) return false;
        if (!WormholeConfig.get().requireMount) return true;
        if (UltraBeastWorlds.isHome(player.level()) || UltraZones.isZone(player.level())) return true;
        if (CustomWormholes.isCustomWorld(player.level())) return true;
        return isOnAllowedMount(player) || WaysHome.wasLeftBehind(wormhole, player);
    }

    public static void markEntered(ServerPlayer player) {
        ENTERED_AT.put(player.getUUID(), player.server.getTickCount());
    }

    static void startRide(ServerPlayer player, Vec3 returnPos, float returnYaw, @Nullable WormholeOrder order,
                          boolean commanded) {
        ServerLevel warp = player.server.getLevel(Wormholes.ULTRA_WARP);
        if (warp == null) {
            Wormholes.LOGGER.error("Ultra Warp dimension is missing; is the mod's datapack loaded?");
            return;
        }
        Pokemon ridden = Mounts.getMountedPokemon(player.getVehicle());
        Pokemon mountPokemon = commanded ? Mounts.getRandomMount(player) : Mounts.findMount(player);
        if (commanded && mountPokemon == null) mountPokemon = Mounts.createTemporaryMount(player);
        List<ServerPlayer> passengers = List.of();
        if (ridden != null && (ridden == mountPokemon || commanded && mountPokemon != null)) passengers = getPassengers(player);
        List<ServerPlayer> riders = new ArrayList<>(List.of(player));
        riders.addAll(passengers);

        HomePoint home = getReturnPoint(player, new HomePoint(player.level().dimension(), returnPos, returnYaw));
        for (ServerPlayer rider : riders) {
            WaysHome.onPlayerLeft(rider);
            ServerPlayNetworking.send(rider, RideMusicPayload.INSTANCE);
            rider.setAttached(Wormholes.RETURN_POINT, home);
        }
        passengers.forEach(Mounts::dismount);
        Mounts.dismount(player);
        if (ridden != null) Mounts.putAway(ridden, player);
        if (mountPokemon != null && mountPokemon != ridden) Mounts.putAway(mountPokemon, player);

        int slot = USED_SLOTS.nextClearBit(0);
        USED_SLOTS.set(slot);
        Vec3 anchor = new Vec3(slot * ANCHOR_SPACING + 8.5, ANCHOR_Y, 8.5);
        warp.getChunk(BlockPos.containing(anchor));
        for (ServerPlayer rider : riders) teleport(rider, warp, anchor, 0f);
        if (mountPokemon != null) mountAll(player, passengers, mountPokemon, warp, anchor, 0f);

        long seed = warp.getRandom().nextLong();
        List<WaystoneLinks.Target> waystones = List.of();
        if (order == WormholeOrder.WAYSTONES) {
            waystones = WaystoneWormholes.sortByDistance(WaystoneWormholes.getDestinations(player), returnPos);
            order = null;
        }
        TunnelLayout layout = createLayout(player.server, seed, order, waystones, returnPos);
        RideSession session = new RideSession(seed, slot, anchor, mountPokemon, layout, waystones, order);
        startSession(player, riders, session);
    }

    private static void startSession(ServerPlayer player, List<ServerPlayer> riders, RideSession session) {
        SESSIONS.put(player.getUUID(), session);
        WormholesAdvancements.onRideStarted(player);
        for (ServerPlayer rider : riders) {
            RunCooldown.start(rider);
            STRAY_TICKS.remove(rider.getUUID());
            if (rider != player) {
                session.passengers.add(rider.getUUID());
                DRIVER_OF.put(rider.getUUID(), player.getUUID());
            }
            session.sendStart(rider, rider != player);
            CosmicJar.maybeCharge(rider);
        }
    }

    private static TunnelLayout createLayout(MinecraftServer server, long seed, @Nullable WormholeOrder order,
                                             List<WaystoneLinks.Target> waystones, Vec3 returnPos) {
        if (!waystones.isEmpty()) {
            List<String> names = waystones.stream().map(WaystoneLinks.Target::name).toList();
            return TunnelLayout.fixed(seed, WaystoneWormholes.createWormholes(seed, waystones, returnPos), names);
        }
        boolean gameColours = WormholeConfig.get().gameWormholeColours;
        boolean legendaries = server.getGameRules().getBoolean(Wormholes.ENABLE_LEGENDARY_WORMHOLE);
        if (order == null) return TunnelLayout.seeded(seed, gameColours, legendaries, null, 0);
        return TunnelLayout.seeded(seed, gameColours, legendaries, WormholeDestinations.getKind(order.world()), order.rings());
    }

    private static @Nullable PokemonEntity mountAll(ServerPlayer player, List<ServerPlayer> passengers, Pokemon pokemon,
                                                    ServerLevel level, Vec3 pos, float yaw) {
        PokemonEntity mount = Mounts.mountPlayer(player, pokemon, level, pos, yaw);
        if (mount != null) Mounts.seatPassengers(passengers, mount);
        return mount;
    }

    private static HomePoint getReturnPoint(ServerPlayer player, HomePoint point) {
        if (!isUltra(point.dimension())) {
            player.setAttached(Wormholes.ULTRA_HOME, point);
            return point;
        }
        HomePoint last = player.getAttachedOrElse(Wormholes.ULTRA_HOME, HomePoint.worldSpawn(player.server));
        if (isUltra(last.dimension())) return HomePoint.worldSpawn(player.server);
        return last;
    }

    private static boolean isUltra(ResourceKey<Level> dimension) {
        return dimension == Wormholes.ULTRA_WARP || UltraBeastWorlds.isHome(dimension);
    }

    private static void teleport(ServerPlayer player, ServerLevel level, Vec3 pos, float yaw) {
        player.teleportTo(level, pos.x, pos.y, pos.z, yaw, 0f);
        player.setDeltaMovement(Vec3.ZERO);
        player.fallDistance = 0;
    }

    private static void endRide(ServerPlayer player) {
        COOLDOWN_UNTIL.put(player.getUUID(), player.serverLevel().getGameTime() + REENTRY_COOLDOWN_TICKS);
        ServerPlayNetworking.send(player, RideEndPayload.INSTANCE);
        CosmicJar.maybeCharge(player);
    }

    private static List<Vec3> findLandings(ServerPlayer driver, List<ServerPlayer> passengers, ServerLevel level, Vec3 pos,
                                           float yaw, @Nullable WormholeEntity exit, boolean keepPos) {
        List<ServerPlayer> group = new ArrayList<>(passengers);
        group.add(driver);
        return PassengerLandings.findLandings(level, pos, yaw, group.size(), group, exit, keepPos);
    }

    private static void landPassengers(List<ServerPlayer> passengers, ServerLevel level, List<Vec3> spots, float yaw) {
        for (int i = 0; i < passengers.size(); i++) {
            ServerPlayer passenger = passengers.get(i);
            passenger.removeAttached(Wormholes.RETURN_POINT);
            teleport(passenger, level, spots.get(i + 1), yaw);
            endRide(passenger);
        }
    }

    static void flashScreen(ServerPlayer player, int ticks) {
        for (ServerPlayer rider : getRiders(player)) ServerPlayNetworking.send(rider, new WarpFlashPayload(ticks));
    }

    public static void returnHome(ServerPlayer player) {
        sendHome(player, player.removeAttached(Wormholes.RETURN_POINT), true);
    }

    public static boolean unstick(ServerPlayer player) {
        if (!isRiding(player) && !UltraWarpRules.inWarp(player)) return false;
        if (leaveDriver(player)) Mounts.dismount(player);
        STRAY_TICKS.remove(player.getUUID());
        sendHome(player, player.removeAttached(Wormholes.RETURN_POINT), false);
        return true;
    }

    static void sendHome(ServerPlayer player, HomePoint returnPoint) {
        sendHome(player, returnPoint, true);
    }

    private static void sendHome(ServerPlayer player, @Nullable HomePoint returnPoint, boolean remount) {
        if (returnPoint != null) returnPoint = getReturnPoint(player, returnPoint);
        HomePoint home = HomePoint.orWorldSpawn(player.server, returnPoint);
        ServerLevel level = player.server.getLevel(home.dimension());
        List<ServerPlayer> passengers = getPassengers(player);
        Pokemon mountPokemon = leaveRide(player);
        level.getChunk(BlockPos.containing(home.pos()));
        Vec3 ground = LandingGround.findBelow(level, home.pos());
        List<Vec3> spots = findLandings(player, passengers, level, ground, home.yRot(), null, false);
        teleport(player, level, spots.getFirst(), home.yRot());
        landPassengers(passengers, level, spots, home.yRot());
        if (mountPokemon != null && remount && !Mounts.isTemporary(mountPokemon)) {
            mountAll(player, passengers, mountPokemon, level, spots.getFirst(), home.yRot());
        }
        endRide(player);
    }

    private static @Nullable Pokemon leaveRide(ServerPlayer player) {
        Entity vehicle = player.getVehicle();
        getPassengers(player).forEach(Mounts::dismount);
        RideSession session = SESSIONS.remove(player.getUUID());
        if (session != null) freeSlot(session);
        if (vehicle != null) {
            for (Entity rider : List.copyOf(vehicle.getPassengers())) {
                if (rider instanceof ServerPlayer riding) Mounts.dismount(riding);
            }
        }
        Pokemon mountPokemon = null;
        if (session != null) mountPokemon = session.mount;
        if (mountPokemon == null) mountPokemon = Mounts.getMountedPokemon(vehicle);
        if (mountPokemon != null) Mounts.putAway(mountPokemon, player);
        return mountPokemon;
    }

    static void arriveThroughWormhole(ServerPlayer player, RideSession session, WarpTunnel.Wormhole wormhole,
                                      WormholeDestinations.Plan plan) {
        HomePoint home = takeReturnPoint(player);
        Arrival arrival = WormholeDestinations.findLanding(player.server, plan, session.landingSearch);
        if (session.layout.isUncharted(wormhole.index())) {
            int lifetime = UNCHARTED_EXIT_TICKS + WormholeEntity.CLOSE_TICKS;
            travel(player, arrival, WormholeExits.openBehind(arrival, wormhole.type(), lifetime, true));
            return;
        }
        WormholeEntity exit = WormholeExits.openReturnWormhole(arrival, home, wormhole.type(), player);
        List<ServerPlayer> passengers = travel(player, arrival, exit);
        exit.setRainbow(wormhole.rainbow());
        WormholeDestinations.spawnWild(arrival, wormhole.rainbow(), player, passengers);
    }

    static void arriveAtWaystone(ServerPlayer player, WaystoneLinks.Target target) {
        HomePoint home = takeReturnPoint(player);
        Arrival arrival = WaystoneWormholes.findLanding(player.server, target)
                .map(landing -> WormholeDestinations.createArrival(landing.level(), landing.pos(), landing.yaw()))
                .orElseGet(() -> {
                    ServerLevel level = WormholeDestinations.getLevelOrOverworld(player.server, target.dimension());
                    Vec3 groundPos = LandingGround.findBelow(level, Vec3.atBottomCenterOf(target.pos().above()));
                    return WormholeDestinations.createArrival(level, groundPos, player.getYRot());
                });
        travel(player, arrival, WormholeExits.openReturnWormhole(arrival, home, WormholeType.BLUE, player));
    }

    static void arriveNearStructure(ServerPlayer player, StructureWormholes.Target target, WormholeKind type) {
        HomePoint home = takeReturnPoint(player);
        ServerLevel level = WormholeDestinations.getLevelOrOverworld(player.server, target.dimension());
        StructureWormholes.SkySpot spot = StructureWormholes.findSkySpot(level, target.pos(), level.getRandom());

        List<ServerPlayer> passengers = getPassengers(player);
        Pokemon mountPokemon = leaveRide(player);
        putAwayParty(player);
        boolean mounted = mountPokemon != null && !Mounts.isTemporary(mountPokemon);
        boolean flying = mounted && Mounts.canFly(mountPokemon);
        WormholeEntity exit = WormholeExits.openWormhole(level, spot.base(), spot.yaw(), 0f, 1f, type, 0, false);
        WaysHome.track(exit, home, player, passengers, false);
        Vec3 landing = spot.pos();
        if (!flying) landing = LandingGround.findBelow(level, landing);
        List<Vec3> spots = findLandings(player, passengers, level, landing, spot.yaw(), exit, flying);
        Vec3 pos = spots.getFirst();
        teleport(player, level, pos, spot.yaw());
        endRide(player);
        landPassengers(passengers, level, spots, spot.yaw());
        if (!mounted) return;
        PokemonEntity mount = mountAll(player, passengers, mountPokemon, level, pos, spot.yaw());
        if (flying) RiderArrival.start(player, passengers, mount, exit.getCenter(), pos);
    }

    public static Component getDimensionName(ServerLevel level) {
        ResourceLocation id = level.dimension().location();
        String key = "hyperspace_wormholes.dimension." + id.getPath();
        return Component.translatableWithFallback(key, StructureWormholes.getDisplayName(id));
    }

    private static HomePoint takeReturnPoint(ServerPlayer player) {
        HomePoint home = player.removeAttached(Wormholes.RETURN_POINT);
        if (home != null) return home;
        return HomePoint.worldSpawn(player.server);
    }

    public static List<ServerPlayer> travel(ServerPlayer player, Arrival arrival, WormholeEntity exit) {
        List<ServerPlayer> passengers = getPassengers(player);
        leaveRide(player);
        putAwayParty(player);
        float yaw = exit.getYRot();
        if (PassengerLandings.isAtZoneArrival(arrival.level(), arrival.pos())) yaw = arrival.yaw();
        List<Vec3> spots = findLandings(player, passengers, arrival.level(), arrival.pos(), yaw, exit, false);
        teleport(player, arrival.level(), spots.getFirst(), yaw);
        endRide(player);
        landPassengers(passengers, arrival.level(), spots, yaw);
        return passengers;
    }

    private static void putAwayParty(ServerPlayer player) {
        for (Pokemon pokemon : Cobblemon.INSTANCE.getStorage().getParty(player)) Mounts.putAway(pokemon, player);
    }

    public static boolean blocksDismount(ServerPlayer player) {
        return !Mounts.allowDismount && player.isAlive() && (isRiding(player) || RiderArrival.isEmerging(player));
    }

    public static void hopOffToTeleport(ServerPlayer player) {
        if (blocksDismount(player)) Mounts.dismount(player);
    }

    public static void handleRideState(ServerPlayer player, RideStatePayload state) {
        RideSession session = SESSIONS.get(player.getUUID());
        if (session == null) return;
        session.handleState(player, state);
    }

    public static void tick(MinecraftServer server) {
        StrayPokemon.removeTemporaryMounts(SESSIONS.values());
        RideEntries.tick(server);
        SESSIONS.entrySet().removeIf(entry -> {
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            if (player != null && UltraWarpRules.inWarp(player)) return false;
            freeSlot(entry.getValue());
            if (player != null) ServerPlayNetworking.send(player, RideEndPayload.INSTANCE);
            for (UUID id : entry.getValue().passengers) {
                ServerPlayer passenger = server.getPlayerList().getPlayer(id);
                boolean left = passenger != null && !UltraWarpRules.inWarp(passenger);
                if (left) ServerPlayNetworking.send(passenger, RideEndPayload.INSTANCE);
            }
            return true;
        });

        // Arriving takes the ride out of SESSIONS. That can't happen while going through them
        Map<ServerPlayer, RideSession> arriving = new HashMap<>();
        SESSIONS.forEach((id, session) -> {
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (session.tickUntilArrival(player)) arriving.put(player, session);
        });
        arriving.forEach((player, session) -> session.onArrive.accept(player));

        ServerLevel warp = server.getLevel(Wormholes.ULTRA_WARP);
        if (warp == null) return;
        if (server.getTickCount() % 10 == 0) StrayPokemon.removeFromWarp(warp, SESSIONS);
        for (ServerPlayer player : List.copyOf(warp.players())) {
            if (isRiding(player) || STRAY_TICKS.merge(player.getUUID(), 1, Integer::sum) < STRAY_GRACE_TICKS) continue;
            STRAY_TICKS.remove(player.getUUID());
            returnHome(player);
        }
    }

    public static void onDisconnect(ServerPlayer player) {
        RideSession session = SESSIONS.remove(player.getUUID());
        if (session != null) {
            freeSlot(session);
            if (Mounts.isTemporary(session.mount)) {
                Mounts.dismount(player);
                Mounts.putAway(session.mount, player);
            }
        }
        leaveDriver(player);
        STRAY_TICKS.remove(player.getUUID());
        COOLDOWN_UNTIL.remove(player.getUUID());
        ENTERED_AT.remove(player.getUUID());
        RideEntries.onDisconnect(player);
    }

    private static void freeSlot(RideSession session) {
        USED_SLOTS.clear(session.slot);
        session.passengers.forEach(DRIVER_OF::remove);
    }

    static void removePassenger(UUID passenger) {
        DRIVER_OF.remove(passenger);
    }

    private static boolean leaveDriver(ServerPlayer player) {
        UUID driver = DRIVER_OF.remove(player.getUUID());
        if (SESSIONS.containsKey(driver)) SESSIONS.get(driver).passengers.remove(player.getUUID());
        return driver != null;
    }
}
