package dev.hyperspacewormholes.wormholes.ride;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.cobblemon.mod.common.net.messages.client.effect.SpawnSnowstormEntityParticlePacket;
import com.cobblemon.mod.common.pokemon.Pokemon;
import dev.hyperspacewormholes.wormholes.*;
import dev.hyperspacewormholes.wormholes.compat.WaystoneLinks;
import dev.hyperspacewormholes.wormholes.network.*;
import java.util.*;
import java.util.function.Consumer;
import net.minecraft.network.protocol.game.ClientboundSetPassengersPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

final class RideSession {
    private static final int FLASH_TICKS = 15;
    private static final int CLOSE_TICKS = 34;
    private static final int MAX_LOADING_TICKS = 200;
    // How far ahead of the top speed a game can get before it's cheating. Covers lag at the start
    private static final int SPARE_TICKS = 40;

    final long seed;
    final int slot;
    final Vec3 anchor;
    final @Nullable Pokemon mount;
    final TunnelLayout layout;
    final List<WaystoneLinks.Target> waystones;
    final @Nullable WormholeOrder order;
    final List<UUID> passengers = new ArrayList<>();
    final Stamina stamina = new Stamina();
    int ticks;
    int nextWormhole;
    int nextGoldRing;
    int dragTarget = -1;
    int arriveAt = -1;
    int loadedAt = -1;
    double progress;
    double warpDistance;
    @Nullable FlatLandingSearch landingSearch;
    Consumer<ServerPlayer> onArrive = UltraWarpRide::returnHome;

    RideSession(long seed, int slot, Vec3 anchor, @Nullable Pokemon mount, TunnelLayout layout,
            List<WaystoneLinks.Target> waystones, @Nullable WormholeOrder order) {
        this.seed = seed;
        this.slot = slot;
        this.anchor = anchor;
        this.mount = mount;
        this.layout = layout;
        this.waystones = waystones;
        this.order = order;
    }

    void sendStart(ServerPlayer rider, boolean isPassenger) {
        List<RideStartPayload.WaystoneHole> holes = new ArrayList<>();
        for (WarpTunnel.Wormhole hole : layout.fixed()) {
            String name = layout.getName(hole.index());
            holes.add(new RideStartPayload.WaystoneHole(hole.distance(), hole.x(), hole.y(), hole.type().getId(), name));
        }
        int legend = Mounts.getLegend(mount).ordinal();
        String only = layout.only() == null ? "" : layout.only().getId();
        PacketDistributor.sendToPlayer(rider, new RideStartPayload(seed, legend, holes, isPassenger,
                layout.gameColours(), layout.legendaries(), only, layout.onlyRings()));
    }

    boolean tickUntilArrival(ServerPlayer player) {
        passengers.removeIf(id -> {
            ServerPlayer passenger = player.server.getPlayerList().getPlayer(id);
            boolean gone = passenger == null || !passenger.isAlive() || !UltraWarpRules.inWarp(passenger);
            if (!gone) return false;
            UltraWarpRide.removePassenger(id);
            if (passenger != null) PacketDistributor.sendToPlayer(passenger, RideEndPayload.INSTANCE);
            return true;
        });

        ticks++;
        if (loadedAt < 0 && ticks >= MAX_LOADING_TICKS) loadedAt = ticks;
        int flownTicks = loadedAt >= 0 ? ticks - loadedAt : 0;
        if (flownTicks > WarpTunnel.OPENING_TICKS) stamina.tick(flownTicks - WarpTunnel.OPENING_TICKS);

        if (stamina.isExhausted() && dragTarget < 0 && arriveAt < 0) {
            dragTarget = layout.firstWormholeAfter(progress);
            if (Double.isInfinite(layout.getWormhole(dragTarget).distance())) {
                arriveAt = ticks + FLASH_TICKS;
                UltraWarpRide.flashScreen(player, FLASH_TICKS);
            }
        }

        if (mount != null) keepMounted(player);
        boolean landingReady = landingSearch == null || landingSearch.tick();
        return landingReady && arriveAt >= 0 && ticks >= arriveAt;
    }

    private void keepMounted(ServerPlayer player) {
        PokemonEntity entity = mount.getEntity();
        if (player.getVehicle() instanceof PokemonEntity ridden && !ridden.isRemoved()
                && ridden.getPokemon().getUuid().equals(mount.getUuid())) entity = ridden;
        boolean inLevel = entity != null && !entity.isRemoved() && entity.level() == player.level();
        if (inLevel && player.getVehicle() == entity && entity.hasPassenger(player)) {
            if (ticks % 10 == 0) Mounts.seatPassengers(UltraWarpRide.getPassengers(player), entity);
            if (ticks % 20 != 0) return;
            ClientboundSetPassengersPacket packet = new ClientboundSetPassengersPacket(entity);
            for (ServerPlayer rider : UltraWarpRide.getRiders(player)) rider.connection.send(packet);
        } else if (ticks % 10 == 0 && inLevel) {
            entity.setPos(anchor);
            entity.setDeltaMovement(Vec3.ZERO);
            Mounts.seatPlayer(player, entity);
        } else if (ticks % 10 == 0) {
            Mounts.dismount(player);
            Mounts.putAway(mount, player);
            Mounts.mountPlayer(player, mount, player.serverLevel(), anchor, 0f);
        }
    }

    // The driver's game does the steering and could send anything. Going way too fast or far doesn't count
    void handleState(ServerPlayer player, RideStatePayload state) {
        if (loadedAt < 0) loadedAt = ticks;
        if (!Double.isFinite(state.progress())) return;
        double furthest = (ticks + SPARE_TICKS) * (double) WarpTunnel.MAX_SPEED * stamina.getSpeedFactor();
        double newProgress = Mth.clamp(state.progress(), progress, furthest);
        warpDistance = Math.min(WarpTunnel.MAX_WARP_DISTANCE,
                warpDistance + layout.getWarpDistance(newProgress - progress));

        float offX = Float.isFinite(state.offX()) ? state.offX() : 0;
        float offY = Float.isFinite(state.offY()) ? state.offY() : 0;
        float length = Mth.sqrt(offX * offX + offY * offY);
        if (length > WarpTunnel.MAX_OFFSET) {
            offX *= WarpTunnel.MAX_OFFSET / length;
            offY *= WarpTunnel.MAX_OFFSET / length;
        }

        collectGoldRings(player, newProgress, offX, offY);
        checkWormholes(player, newProgress, offX, offY);
        progress = newProgress;
        if (passengers.isEmpty()) return;
        RideFollowPayload follow = new RideFollowPayload(newProgress, offX, offY);
        for (ServerPlayer passenger : UltraWarpRide.getPassengers(player)) PacketDistributor.sendToPlayer(passenger, follow);
    }

    private void collectGoldRings(ServerPlayer player, double newProgress, float offX, float offY) {
        while (WarpTunnel.goldRingPassedAt(seed, nextGoldRing) <= newProgress) {
            WarpTunnel.GoldRing ring = WarpTunnel.goldRing(seed, nextGoldRing);
            nextGoldRing++;
            if (ring == null || !WarpTunnel.touches(ring, offX, offY)) continue;
            stamina.collectRing();
            showStatBoost(player);
        }
    }

    private void checkWormholes(ServerPlayer player, double newProgress, float offX, float offY) {
        while (arriveAt < 0) {
            WarpTunnel.Wormhole wormhole = layout.getWormhole(nextWormhole);
            if (wormhole.distance() > newProgress) return;
            nextWormhole++;
            boolean dragged = dragTarget >= 0 && wormhole.index() >= dragTarget;
            if (dragged || layout.isUncharted(wormhole.index()) || WarpTunnel.touches(wormhole, offX, offY)) {
                goThrough(player, wormhole);
            }
        }
    }

    private void goThrough(ServerPlayer player, WarpTunnel.Wormhole wormhole) {
        arriveAt = ticks + CLOSE_TICKS;
        UltraWarpRide.flashScreen(player, CLOSE_TICKS);
        for (ServerPlayer rider : UltraWarpRide.getRiders(player)) WormholesAdvancements.onWormholeEntered(rider, wormhole.rings());

        HomePoint start = player.getExistingData(Wormholes.RETURN_POINT).orElse(HomePoint.worldSpawn(player.server));
        WormholeDestinations.Plan plan;
        if (layout.isUncharted(wormhole.index())) {
            plan = WormholeDestinations.planUncharted(player.server, start, warpDistance, seed);
        } else if (layout.isFixed()) {
            onArrive = rider -> UltraWarpRide.arriveAtWaystone(rider, waystones.get(wormhole.index()));
            return;
        } else if (order != null) {
            plan = WormholeDestinations.planOrder(player, order, start.pos(), WarpTunnel.getLightYears(warpDistance));
        } else {
            plan = WormholeDestinations.plan(player, wormhole, seed, warpDistance, start);
            StructureWormholes.Target structure = findStructure(player, wormhole, plan);
            if (structure != null) {
                onArrive = rider -> UltraWarpRide.arriveNearStructure(rider, structure, wormhole.type());
                return;
            }
        }
        landingSearch = FlatLandingSearch.start(player.server, plan);
        onArrive = rider -> UltraWarpRide.arriveThroughWormhole(rider, this, wormhole, plan);
    }

    private StructureWormholes.@Nullable Target findStructure(ServerPlayer player, WarpTunnel.Wormhole wormhole,
                                                              WormholeDestinations.Plan plan) {
        if (!wormhole.type().leadsToStructures()) return null;
        long structureSeed = seed ^ (wormhole.index() * 0x632BE59BD9B4E019L);
        return StructureWormholes.findStructure(player.server, wormhole.type(), wormhole.rings(), plan.x(), plan.z(), structureSeed);
    }

    private static void showStatBoost(ServerPlayer player) {
        if (player.getVehicle() == null) return;
        SpawnSnowstormEntityParticlePacket packet = new SpawnSnowstormEntityParticlePacket(Wormholes.id("statup_quiet"),
                player.getVehicle().getId(), List.of("middle", "root"), null, List.of());
        UltraWarpRide.getRiders(player).forEach(packet::sendToPlayer);
    }
}
