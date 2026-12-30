package dev.hyperspacewormholes.wormholes.ride;

import com.cobblemon.mod.common.api.riding.RidingStyle;
import com.cobblemon.mod.common.api.riding.behaviour.ActiveRidingContext;
import com.cobblemon.mod.common.battles.BattleRegistry;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import dev.hyperspacewormholes.wormholes.Wormholes;
import dev.hyperspacewormholes.wormholes.world.Zone;
import java.util.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

public final class UltraZones {
    private static final Map<ResourceKey<Level>, String> ZONE_FILES = Map.ofEntries(
            Map.entry(Wormholes.WILDS_CLIFF, "wilds_289"), Map.entry(Wormholes.WILDS_CRAG, "wilds_290"),
            Map.entry(Wormholes.WILDS_CAVE, "wilds_291"), Map.entry(Wormholes.WILDS_WATER, "wilds_292"),
            Map.entry(Wormholes.ULTRA_JUNGLE, "jungle_286"), Map.entry(Wormholes.ULTRA_DEEP_SEA, "deep_sea_277"),
            Map.entry(Wormholes.ULTRA_CRATER, "crater_283"), Map.entry(Wormholes.ULTRA_PLANT, "plant_282"),
            Map.entry(Wormholes.ULTRA_DESERT, "desert_284"), Map.entry(Wormholes.ULTRA_MEGALOPOLIS, "megalo_281"),
            Map.entry(Wormholes.ULTRA_RUIN, "ruin_288"), Map.entry(Wormholes.ULTRA_FOREST, "forest_285"));
    public static final List<ResourceKey<Level>> WILDS = List.of(Wormholes.WILDS_CLIFF, Wormholes.WILDS_CRAG,
            Wormholes.WILDS_CAVE, Wormholes.WILDS_WATER);
    public static final List<ResourceKey<Level>> ZONE_ONLY = List.of(Wormholes.WILDS_CLIFF, Wormholes.WILDS_CRAG,
            Wormholes.WILDS_CAVE, Wormholes.WILDS_WATER, Wormholes.ULTRA_DEEP_SEA, Wormholes.ULTRA_MEGALOPOLIS,
            Wormholes.ULTRA_RUIN, Wormholes.ULTRA_FOREST);
    // Further than this in one tick is a teleport, so walls in between don't count
    private static final double TELEPORTED = 10;
    private static final double MAX_OUTSIDE_DISTANCE = 1.5;
    // Counted from the corner of the Ultra Ruin's map
    private static final int RUIN_ARRIVAL_X = 68;
    private static final int RUIN_ARRIVAL_Z = 210;
    private static final int BEAMS_FROM_Z = 104;
    private static final int BEAMS_TO_Z = 123;
    private static final int LONG_BEAMS_FROM_X = 51;
    private static final int LONG_BEAMS_TO_Z = 177;
    private static final Map<UUID, SafePos> LAST_INSIDE = new HashMap<>();

    record SafePos(ResourceKey<Level> dimension, Vec3 pos) {}

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(UltraZones::tick);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> LAST_INSIDE.clear());
    }

    public static boolean isSky(Level level) {
        return level.dimension() == Wormholes.WILDS_CLIFF;
    }

    static boolean isBuiltIn(ResourceKey<Level> world) {
        return ZONE_FILES.containsKey(world);
    }

    static Zone getBuiltIn(ResourceKey<Level> world) {
        return Zone.get(ZONE_FILES.get(world));
    }

    public static boolean isZone(Level level) {
        return isBuiltIn(level.dimension()) || UltraWorlds.has(level.dimension());
    }

    public static boolean isUltraSpace(Level level) {
        return isZone(level) || level.dimension() == Wormholes.ULTRA_WARP;
    }

    public static @Nullable Zone getZone(@Nullable Level level) {
        if (level == null) return null;
        ResourceKey<Level> world = level.dimension();
        if (!isBuiltIn(world)) return UltraWorlds.getZone(world);
        Zone changed = UltraWorlds.getChangedZone(world);
        if (changed != null) return changed;
        return getBuiltIn(world);
    }

    public static boolean isStoppedByWalls(Entity entity) {
        if (entity instanceof Player player) return !player.isSpectator();
        return entity.hasPassenger(passenger -> passenger instanceof Player player && !player.isSpectator());
    }

    public static boolean isCreative(Entity entity) {
        if (entity instanceof Player player) return player.isCreative();
        return entity.getPassengers().stream().allMatch(passenger -> !(passenger instanceof Player player) || player.isCreative());
    }

    public static boolean isNoFlyArea(Level level, double x, double z) {
        if (level.dimension() != Wormholes.ULTRA_RUIN) return false;
        BlockPos arrival = getBuiltIn(Wormholes.ULTRA_RUIN).getNearest(x, z).arrival();
        double beamX = x - arrival.getX() + RUIN_ARRIVAL_X;
        double beamZ = z - arrival.getZ() + RUIN_ARRIVAL_Z;
        double end = beamX >= LONG_BEAMS_FROM_X ? LONG_BEAMS_TO_Z : BEAMS_TO_Z;
        return beamZ >= BEAMS_FROM_Z && beamZ < end;
    }

    public static boolean allows(Zone zone, Entity entity, double x, double y, double z) {
        return zone.isAllowedAt(x, y, z) && !(isFlyingMount(entity) && isNoFlyArea(entity.level(), x, z));
    }

    public static Vec3 keepGrounded(Entity entity, Vec3 pos, Vec3 move) {
        Level level = entity.level();
        if (!isFlyingMount(entity) || isNoFlyArea(level, pos.x, pos.z)) return move;
        if (!isNoFlyArea(level, pos.x + move.x, pos.z + move.z)) return move;
        if (!isNoFlyArea(level, pos.x + move.x, pos.z)) return new Vec3(move.x, move.y, 0);
        return new Vec3(0, move.y, isNoFlyArea(level, pos.x, pos.z + move.z) ? 0 : move.z);
    }

    private static boolean isFlyingMount(Entity entity) {
        if (!(entity instanceof PokemonEntity pokemon) || pokemon.getRidingController() == null) return false;
        ActiveRidingContext context = pokemon.getRidingController().getContext();
        return context != null && context.getStyle() == RidingStyle.AIR;
    }

    public static boolean isOnFlatWall(Entity entity) {
        Zone zone = getZone(entity.level());
        return zone != null && zone.isStandingOnWall(entity.position(), entity.getBbWidth() / 2);
    }

    private static void tick(MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (player.isSpectator() || !isZone(player.level())) continue;
            keepInside(player.serverLevel(), player, getZone(player.level()));
        }
    }

    private static void keepInside(ServerLevel level, ServerPlayer player, Zone zone) {
        Entity body = player.getRootVehicle();
        Vec3 pos = body.position();
        SafePos last = LAST_INSIDE.get(player.getUUID());
        SafePos here = new SafePos(level.dimension(), pos);
        if (zone.walls() == null) {
            if (zone.isAllowedAt(pos.x, pos.y, pos.z)) LAST_INSIDE.put(player.getUUID(), here);
            else putBack(level, player, body, zone, last);
            return;
        }
        if (BattleRegistry.getBattleByParticipatingPlayer(player) != null) return;
        if (pos.y < level.getMinBuildHeight()) {
            body.fallDistance = 0;
            player.fallDistance = 0;
            putBack(level, player, body, zone, null);
            LAST_INSIDE.remove(player.getUUID());
        } else if (zone.isCustom() && isCreative(body)) {
            LAST_INSIDE.put(player.getUUID(), here);
        } else if (walkedThroughWall(zone, last, here, body) || zone.isOutside(pos, MAX_OUTSIDE_DISTANCE)) {
            putBack(level, player, body, zone, last);
        } else if (!zone.isOutside(pos, 0)) {
            LAST_INSIDE.put(player.getUUID(), here);
        }
    }

    private static boolean walkedThroughWall(Zone zone, @Nullable SafePos last, SafePos here, Entity body) {
        if (last == null || last.dimension() != here.dimension()) return false;
        if (last.pos().distanceToSqr(here.pos()) >= TELEPORTED * TELEPORTED) return false;
        return zone.hasCrossedWall(last.pos(), here.pos(), body.getBbHeight());
    }

    static void putBack(ServerLevel level, ServerPlayer player, Entity body, Zone zone, @Nullable SafePos last) {
        Zone copy = zone.getNearest(body.getX(), body.getZ());
        Vec3 back = copy.getStandingPos(copy.arrival());
        if (last != null && last.dimension() == level.dimension()) back = last.pos();
        body.setDeltaMovement(Vec3.ZERO);
        if (body == player) player.connection.teleport(back.x, back.y, back.z, player.getYRot(), player.getXRot());
        else body.teleportTo(back.x, back.y, back.z);
        body.hurtMarked = true;
    }
}
