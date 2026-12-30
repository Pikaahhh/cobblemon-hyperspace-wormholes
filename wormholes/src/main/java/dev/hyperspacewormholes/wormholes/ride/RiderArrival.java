package dev.hyperspacewormholes.wormholes.ride;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import dev.hyperspacewormholes.wormholes.network.RiderEmergePayload;
import java.util.*;
import net.minecraft.network.protocol.game.ClientboundSetPassengersPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

public final class RiderArrival {
    public static final float EXIT_PITCH = 8f;
    private static final int EMERGE_TICKS = 80;
    private static final int SETTLE_TICKS = 15;
    private static final int GUARD_TICKS = 5 * 20;
    private static final int TIMEOUT_TICKS = EMERGE_TICKS + SETTLE_TICKS + 25 * 20;
    private static final double VIEW_RANGE = 128;

    private static final Map<UUID, Rider> RIDERS = new HashMap<>();
    private static final List<Guard> GUARDS = new ArrayList<>();
    private static int ticks;

    private record Guard(ServerPlayer player, PokemonEntity mount, int until) {}

    private static final class Rider {
        final ServerPlayer player;
        final List<ServerPlayer> passengers;
        final ServerLevel level;
        final Vec3 landing;
        final float yaw;
        @Nullable PokemonEntity mount;
        int age;

        Rider(ServerPlayer player, List<ServerPlayer> passengers, @Nullable PokemonEntity mount, Vec3 landing) {
            this.player = player;
            this.passengers = List.copyOf(passengers);
            this.level = player.serverLevel();
            this.landing = landing;
            this.yaw = player.getYRot();
            this.mount = mount;
        }

        boolean isSeated() {
            return mount != null && !mount.isRemoved() && player.getVehicle() == mount;
        }
    }

    static void start(ServerPlayer player, List<ServerPlayer> passengers, @Nullable PokemonEntity mount, Vec3 wormholePos,
                      Vec3 landing) {
        onDone(player);
        Rider rider = new Rider(player, passengers, mount, landing);
        RIDERS.put(player.getUUID(), rider);
        UltraWarpRules.hold(player);
        rider.passengers.forEach(UltraWarpRules::hold);
        if (mount != null) UltraWarpRules.hold(mount);

        List<Integer> passengerIds = rider.passengers.stream().map(ServerPlayer::getId).toList();
        RiderEmergePayload payload = new RiderEmergePayload(player.getId(), passengerIds, wormholePos, landing,
                EMERGE_TICKS, SETTLE_TICKS, true);
        Set<ServerPlayer> viewers = new LinkedHashSet<>(rider.level.players());
        viewers.removeIf(viewer -> viewer.distanceToSqr(landing) > VIEW_RANGE * VIEW_RANGE);
        viewers.add(player);
        viewers.addAll(rider.passengers);
        for (ServerPlayer viewer : viewers) PacketDistributor.sendToPlayer(viewer, payload);
    }

    public static boolean isEmerging(ServerPlayer player) {
        if (RIDERS.containsKey(player.getUUID())) return true;
        return RIDERS.values().stream().anyMatch(rider -> rider.passengers.contains(player));
    }

    public static void onDone(ServerPlayer player) {
        Rider rider = RIDERS.remove(player.getUUID());
        if (rider != null) release(rider);
    }

    public static void tick(MinecraftServer server) {
        ticks++;
        keepSeated();
        for (Rider rider : List.copyOf(RIDERS.values())) {
            rider.age++;
            if (rider.age % 10 == 0) remount(rider);
            if (rider.age % 10 == 5 && rider.isSeated()) resendPassengers(rider);
            boolean gone = rider.player.isRemoved() || rider.player.level() != rider.level;
            if (gone || rider.age >= TIMEOUT_TICKS) onDone(rider.player);
        }
    }

    private static void remount(Rider rider) {
        if (rider.mount == null) return;
        if (!rider.player.isRemoved() && !rider.isSeated()) {
            UltraWarpRules.release(rider.mount);
            Mounts.dismount(rider.player);
            PokemonEntity newMount = Mounts.mountPlayer(rider.player, rider.mount.getPokemon(), rider.level, rider.landing, rider.yaw);
            if (newMount == null) return;
            rider.mount = newMount;
            UltraWarpRules.hold(rider.mount);
        }
        if (rider.mount.isRemoved()) return;
        Mounts.seatPassengers(rider.passengers.stream().filter(passenger -> !passenger.isRemoved()).toList(), rider.mount);
    }

    private static void release(Rider rider) {
        UltraWarpRules.release(rider.player);
        rider.passengers.forEach(UltraWarpRules::release);
        if (rider.mount == null) return;
        UltraWarpRules.release(rider.mount);
        if (rider.mount.isRemoved()) return;
        if (rider.isSeated()) resendPassengers(rider);
        GUARDS.add(new Guard(rider.player, rider.mount, ticks + GUARD_TICKS));
    }

    private static void resendPassengers(Rider rider) {
        ClientboundSetPassengersPacket packet = new ClientboundSetPassengersPacket(rider.mount);
        rider.level.getChunkSource().broadcast(rider.mount, packet);
        rider.player.connection.send(packet);
        for (ServerPlayer passenger : rider.passengers) passenger.connection.send(packet);
    }

    private static void keepSeated() {
        GUARDS.removeIf(guard -> {
            ServerPlayer player = guard.player();
            if (ticks > guard.until() || player.isRemoved() || !player.isAlive() || player.isShiftKeyDown()) return true;
            return guard.mount().isRemoved() || player.level() != guard.mount().level();
        });
        if (ticks % 5 != 0) return;
        for (Guard guard : GUARDS) {
            if (guard.player().getVehicle() != guard.mount()) Mounts.seatPlayer(guard.player(), guard.mount());
        }
    }

    public static void finishAll() {
        GUARDS.clear();
        RIDERS.values().forEach(RiderArrival::release);
        RIDERS.clear();
    }
}
