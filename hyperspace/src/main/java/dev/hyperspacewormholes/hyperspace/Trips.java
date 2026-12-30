package dev.hyperspacewormholes.hyperspace;

import com.cobblemon.mod.common.Cobblemon;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.cobblemon.mod.common.pokemon.Pokemon;
import dev.hyperspacewormholes.wormholes.Wormholes;
import dev.hyperspacewormholes.wormholes.modes.HwModes;
import java.util.*;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.*;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

public class Trips {
    public static final double ARRIVAL_DISTANCE = 0.35;
    private static final int REMNANT_TICKS = 30;

    private static final Map<UUID, Vec3> entryNormals = new HashMap<>();
    private static final Map<UUID, LostItems.Door> diedAt = new HashMap<>();
    private static final Set<UUID> justArrived = new HashSet<>();
    private static final Map<Rift, Integer> remnants = new HashMap<>();

    public static void register() {
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> remnants.clear());
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> tick(event.getServer()));
        Wormholes.onDisconnect((server, player) -> {
            WorldData.Trip trip = WorldData.trip(player);
            int island = trip.island;
            if (trip == WorldData.Trip.NONE || !server.isRunning()) return;
            trip.island = -1;
            closeIslandIfEmpty(server, island);
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, (LivingDeathEvent event) -> {
            if (!(event.getEntity() instanceof ServerPlayer player)) return;
            WorldData.Trip trip = WorldData.trip(player);
            diedAt.remove(player.getUUID());
            if (trip != WorldData.Trip.NONE && Hyperspace.inHyperspace(player)) {
                Vec3 normal = entryNormals.getOrDefault(player.getUUID(), trip.getFacing());
                diedAt.put(player.getUUID(), new LostItems.Door(trip.dim, trip.base(), normal, trip.splice));
            }
            leave(player, false);
        });
        // Drops come after the trip has ended and still need to know the way back
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, (LivingDropsEvent event) -> {
            LostItems.Door door = diedAt.remove(event.getEntity().getUUID());
            if (door == null) return;
            LostItems.keep((ServerPlayer) event.getEntity(), door, event.getDrops().stream().map(ItemEntity::getItem).toList());
            event.getDrops().clear();
        });
    }

    private static void tick(MinecraftServer server) {
        remnants.replaceAll((rift, ticks) -> ticks - 1);
        remnants.entrySet().removeIf(entry -> {
            if (entry.getValue() > 0 && !entry.getKey().isRemoved()) return false;
            entry.getKey().end();
            return true;
        });
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            WorldData.Trip trip = WorldData.trip(player);
            if (trip != WorldData.Trip.NONE) tickTrip(player, trip);
        }
    }

    private static void tickTrip(ServerPlayer player, WorldData.Trip trip) {
        boolean inHyperspace = Hyperspace.inHyperspace(player);
        if (trip.island >= Zones.FIRST_ID && !Zones.isZone(trip.island)) {
            if (player.tickCount > 20) leave(player, inHyperspace);
            return;
        }
        if (!HoopaEvent.isRunning(trip.island) || HoopaEvent.isCountingDown(trip.island)) trip.ticksLeft--;
        if (trip.ticksLeft <= 0) {
            leave(player, inHyperspace);
            if (inHyperspace && trip.splice) DistortionSplicer.punishPlayer(player);
        } else if (inHyperspace) {
            showTimeLeft(player, trip);
        }
    }

    private static void showTimeLeft(ServerPlayer player, WorldData.Trip trip) {
        if (HoopaEvent.isRunning(trip.island)) {
            Component clock = HoopaEvent.getGlitchedClock(trip.island, getTimeText(trip));
            if (clock != null) player.displayClientMessage(clock, true);
        } else if (trip.splice) {
            if (player.server.getTickCount() % 10 == 0) player.displayClientMessage(createUnknownTime(player.getRandom()), true);
        } else if (trip.ticksLeft % 20 == 0) {
            player.displayClientMessage(Component.literal(getTimeText(trip)), true);
        }
    }

    private static String getTimeText(WorldData.Trip trip) {
        int secondsLeft = (trip.ticksLeft + 19) / 20;
        return "Time Remaining: " + secondsLeft / 60 + "m " + String.format("%02d", secondsLeft % 60) + "s";
    }

    private static Component createUnknownTime(RandomSource random) {
        MutableComponent unknown = Component.literal("???");
        if (random.nextInt(3) == 0) unknown.withStyle(ChatFormatting.OBFUSCATED);
        return Component.literal("Time Remaining: ").append(unknown);
    }

    public static boolean ready(MinecraftServer server) {
        return server.getLevel(Hyperspace.HYPERSPACE) != null;
    }

    public static boolean enter(ServerPlayer player, Portals.Entry portal) {
        if (WorldData.trip(player) != WorldData.Trip.NONE) {
            if (Hyperspace.inHyperspace(player)) return false;
            leave(player, false);
        }
        return start(player, portal);
    }

    public static boolean isInArrivalPortal(ServerPlayer player, boolean inside) {
        if (inside) return justArrived.contains(player.getUUID());
        return justArrived.remove(player.getUUID());
    }

    private static boolean start(ServerPlayer player, Portals.Entry portal) {
        MinecraftServer server = player.server;
        int now = server.getTickCount();
        if (portal.endsAt < 0) portal.endsAt = now + portal.seconds * 20;

        WorldData.Trip trip = createTrip(player, portal, portal.endsAt - now);
        WorldData.get(server).trips.put(player.getUUID(), trip);
        WorldData.get(server).setDirty();

        Zones.Zone zone = Zones.get(portal.island);
        entryNormals.put(player.getUUID(), portal.normal);
        recallParty(player);
        player.teleportTo(server.getLevel(Hyperspace.HYPERSPACE), zone.x, zone.y, zone.z, Set.of(), zone.yaw, 0f);
        justArrived.add(player.getUUID());

        if (!trip.hoopa) LevelScaling.boostParty(player, trip.stars);
        Spawns.clearDrops(portal.island);
        Tasks.onArrive(player, trip);
        if (trip.hoopa) HoopaEvent.enter(player, trip.island);
        if (trip.legendaryPending && !HwModes.playsProgression(player)) HyperspaceAdvancements.fire(player, "legendary");
        if (trip.megaPending) HyperspaceAdvancements.fire(player, "mega");
        playTravelSound(player);
        return true;
    }

    private static WorldData.Trip createTrip(ServerPlayer player, Portals.Entry portal, int ticksLeft) {
        WorldData.Trip trip = new WorldData.Trip();
        trip.dim = portal.level.dimension();
        trip.x = portal.base.x;
        trip.y = portal.base.y;
        trip.z = portal.base.z;
        trip.yaw = player.getYRot();
        trip.ticksLeft = Math.max(20, ticksLeft);
        trip.legendaryChance = portal.legendaryChance;
        trip.alphaChance = portal.alphaChance;
        trip.powers = portal.powers;
        trip.poolSeed = portal.poolSeed;
        trip.legendaryShinyChance = portal.legendaryShinyChance;
        trip.legendaryAlphaChance = portal.legendaryAlphaChance;
        trip.types = new ArrayList<>(portal.types);
        trip.rarity = portal.rarity;
        trip.shinyRolls = portal.shinyRolls;
        trip.stars = portal.stars;
        trip.island = portal.island;
        trip.splice = portal.splice;
        trip.hoopa = portal.hoopa;
        if (!portal.hoopa) {
            trip.megaPending = portal.mega != null || player.getRandom().nextFloat() < DonutBoosts.getMegaChance(trip.stars);
        }
        trip.megaSpecies = getSpeciesName(portal.mega);
        trip.legendaryPending = portal.legendary != null;
        trip.legendarySpecies = getSpeciesName(portal.legendary);
        return trip;
    }

    private static String getSpeciesName(String name) {
        if (name == null || name.equals(DonutBoosts.RANDOM)) return "";
        return name;
    }

    public static void leave(ServerPlayer player, boolean sendBack) {
        WorldData data = WorldData.get(player.server);
        WorldData.Trip trip = data.trips.remove(player.getUUID());
        Vec3 normal = entryNormals.remove(player.getUUID());
        justArrived.remove(player.getUUID());
        if (trip == null) return;
        data.setDirty();
        if (sendBack) sendBack(player, trip, normal == null ? trip.getFacing() : normal);
        Tasks.clearTasks(player);
        closeIslandIfEmpty(player.server, trip.island);
    }

    private static void sendBack(ServerPlayer player, WorldData.Trip trip, Vec3 normal) {
        ServerLevel level = player.server.getLevel(trip.dim);
        if (level == null || trip.x == 0 && trip.y == 0 && trip.z == 0) {
            sendHome(player);
            return;
        }
        Vec3 base = trip.base();
        Vec3 pos = base.add(normal.scale(ARRIVAL_DISTANCE));
        recallParty(player);
        player.teleportTo(level, pos.x, pos.y, pos.z, Set.of(), (float) Math.toDegrees(Math.atan2(-normal.x, normal.z)), 0f);
        if (!Portals.isOpenAt(level, base) && !LostItems.isOpenAt(level, base)) {
            remnants.put(Rift.spawnOpened(level, base, normal, trip.splice), REMNANT_TICKS);
        }
        playTravelSound(player);
    }

    private static void sendHome(ServerPlayer player) {
        BlockPos spawnPos = player.getRespawnPosition();
        ServerLevel level = player.server.getLevel(player.getRespawnDimension());
        if (spawnPos == null || level == null) {
            level = player.server.overworld();
            spawnPos = level.getSharedSpawnPos();
        }
        BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, spawnPos);
        recallParty(player);
        player.teleportTo(level, top.getX() + 0.5, top.getY(), top.getZ() + 0.5, Set.of(), player.getYRot(), 0f);
        playTravelSound(player);
    }

    static void recallParty(ServerPlayer player) {
        for (Pokemon pokemon : Cobblemon.INSTANCE.getStorage().getParty(player)) {
            PokemonEntity entity = pokemon.getEntity();
            if (entity != null && !entity.isRemoved() && entity != player.getVehicle()) pokemon.recall();
        }
    }

    private static void playTravelSound(ServerPlayer player) {
        player.playNotifySound(SoundEvents.PORTAL_TRAVEL, SoundSource.MASTER, 0.4f, 1.4f);
    }

    static void closeIslandIfEmpty(MinecraftServer server, int island) {
        Tasks.removeBoardIfEmpty(server, island);
        if (!Zones.isZone(island) || Portals.hasPortalTo(island)) return;
        if (WorldData.get(server).trips.values().stream().anyMatch(other -> other.island == island)) return;
        HoopaEvent.endEvent(island);
        Zones.removeIsland(server.getLevel(Hyperspace.HYPERSPACE), island);
    }
}
