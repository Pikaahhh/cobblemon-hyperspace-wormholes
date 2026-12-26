package dev.hyperspacewormholes.wormholes.ride;

import com.cobblemon.mod.common.api.riding.RidingStyle;
import com.cobblemon.mod.common.api.riding.behaviour.ActiveRidingContext;
import com.cobblemon.mod.common.api.riding.behaviour.RidingController;
import com.cobblemon.mod.common.battles.BattleRegistry;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import dev.hyperspacewormholes.wormholes.Wormholes;
import dev.hyperspacewormholes.wormholes.world.Zone;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** The Ultra worlds made from zones, and the invisible walls that keep players inside. */
public final class UltraZones {
    private static final Map<ResourceKey<Level>, String> ZONES = Map.ofEntries(Map.entry(Wormholes.WILDS_CLIFF, "wilds_289"),
            Map.entry(Wormholes.WILDS_CRAG, "wilds_290"), Map.entry(Wormholes.WILDS_CAVE, "wilds_291"),
            Map.entry(Wormholes.WILDS_WATER, "wilds_292"), Map.entry(Wormholes.ULTRA_JUNGLE, "jungle_286"),
            Map.entry(Wormholes.ULTRA_DEEP_SEA, "deep_sea_277"), Map.entry(Wormholes.ULTRA_CRATER, "crater_283"),
            Map.entry(Wormholes.ULTRA_PLANT, "plant_282"), Map.entry(Wormholes.ULTRA_DESERT, "desert_284"),
            Map.entry(Wormholes.ULTRA_MEGALOPOLIS, "megalo_281"), Map.entry(Wormholes.ULTRA_RUIN, "ruin_288"),
            Map.entry(Wormholes.ULTRA_FOREST, "forest_285"));
    public static final List<ResourceKey<Level>> WILDS = List.of(Wormholes.WILDS_CLIFF, Wormholes.WILDS_CRAG,
            Wormholes.WILDS_CAVE, Wormholes.WILDS_WATER);
    public static final List<ResourceKey<Level>> ZONE_ONLY = List.of(Wormholes.WILDS_CLIFF, Wormholes.WILDS_CRAG,
            Wormholes.WILDS_CAVE, Wormholes.WILDS_WATER, Wormholes.ULTRA_DEEP_SEA, Wormholes.ULTRA_MEGALOPOLIS, Wormholes.ULTRA_RUIN,
            Wormholes.ULTRA_FOREST);
    private static final Map<UUID, Stood> LAST_INSIDE = new HashMap<>();

    private static final double TELEPORTED = 10;
    private static final double OUTSIDE = 1.5;

    record Stood(ResourceKey<Level> dimension, Vec3 pos) {}

    private UltraZones() {}

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(UltraZones::tick);
    }

    public static boolean isSky(Level level) {
        return level.dimension() == Wormholes.WILDS_CLIFF;
    }

    public static boolean isZone(Level level) {
        return ZONES.containsKey(level.dimension()) || UltraWorlds.zone(level.dimension()) != null;
    }

    public static boolean isUltraSpace(Level level) {
        return isZone(level) || level.dimension() == Wormholes.ULTRA_WARP;
    }

    public static boolean walled(Entity entity) {
        return entity instanceof Player player ? !player.isSpectator()
                : entity.hasPassenger(passenger -> passenger instanceof Player player && !player.isSpectator());
    }

    public static @Nullable Zone of(@Nullable Level level) {
        if (level == null) return null;
        String name = ZONES.get(level.dimension());
        if (name == null) return UltraWorlds.zone(level.dimension());
        Zone filed = UltraWorlds.ours(level.dimension());
        return filed != null ? filed : Zone.get(name);
    }

    public static boolean noFlying(Level level, double x, double z) {
        if (level.dimension() != Wormholes.ULTRA_RUIN) return false;
        Zone zone = Zone.get(ZONES.get(level.dimension())).near(x, z);
        double beamX = x - zone.arrival().getX() + 68, beamZ = z - zone.arrival().getZ() + 210;
        return beamZ >= 104 && beamZ < (beamX >= 51 ? 177 : 123);
    }

    public static boolean allows(Zone zone, Entity entity, double x, double y, double z) {
        return zone.allows(x, y, z) && !(flown(entity) && noFlying(entity.level(), x, z));
    }

    public static Vec3 keepGrounded(Entity entity, Vec3 pos, Vec3 move) {
        Level level = entity.level();
        if (!flown(entity) || noFlying(level, pos.x, pos.z)) return move;
        if (!noFlying(level, pos.x + move.x, pos.z + move.z)) return move;
        if (!noFlying(level, pos.x + move.x, pos.z)) return new Vec3(move.x, move.y, 0);
        if (!noFlying(level, pos.x, pos.z + move.z)) return new Vec3(0, move.y, move.z);
        return new Vec3(0, move.y, 0);
    }

    static @Nullable Zone builtIn(ResourceKey<Level> world) {
        String name = ZONES.get(world);
        return name == null ? null : Zone.get(name);
    }

    static boolean isBuiltIn(ResourceKey<Level> world) {
        return ZONES.containsKey(world);
    }

    private static boolean flown(Entity entity) {
        if (!(entity instanceof PokemonEntity pokemon)) return false;
        RidingController controller = pokemon.getRidingController();
        ActiveRidingContext context = controller == null ? null : controller.getContext();
        return context != null && context.getStyle() == RidingStyle.AIR;
    }

    private static void tick(MinecraftServer server) {
        for (Map.Entry<ResourceKey<Level>, String> entry : ZONES.entrySet()) {
            ServerLevel level = server.getLevel(entry.getKey());
            if (level == null || level.players().isEmpty()) continue;
            Zone zone = of(level);
            if (zone.walls() != null) keepWalled(level, zone);
            else keepInside(level, zone);
        }
        for (ResourceKey<Level> world : UltraWorlds.all()) {
            ServerLevel level = server.getLevel(world);
            if (level != null) keepWalled(level, UltraWorlds.zone(world));
        }
    }

    private static void keepInside(ServerLevel level, Zone zone) {
        for (ServerPlayer player : level.players()) {
            if (player.isSpectator()) continue;
            Entity body = player.getRootVehicle();
            Vec3 pos = body.position();
            if (zone.allows(pos.x, pos.y, pos.z)) {
                LAST_INSIDE.put(player.getUUID(), new Stood(level.dimension(), pos));
            } else {
                putBack(level, player, body, zone, LAST_INSIDE.get(player.getUUID()));
            }
        }
    }

    private static void keepWalled(ServerLevel level, Zone zone) {
        for (ServerPlayer player : level.players()) {
            if (player.isSpectator()) continue;
            if (BattleRegistry.getBattleByParticipatingPlayer(player) != null) continue;
            Entity body = player.getRootVehicle();
            Vec3 pos = body.position();
            Stood last = LAST_INSIDE.get(player.getUUID());
            if (last != null && last.dimension() != level.dimension()) last = null;
            if (pos.y < level.getMinBuildHeight()) {
                body.fallDistance = 0;
                player.fallDistance = 0;
                putBack(level, player, body, zone, null);
                LAST_INSIDE.remove(player.getUUID());
            } else if (zone.custom() && building(body)) {
                LAST_INSIDE.put(player.getUUID(), new Stood(level.dimension(), pos));
            } else if (walkedThroughWall(zone, last, body) || zone.outside(pos, OUTSIDE)) {
                putBack(level, player, body, zone, last);
            } else if (!zone.outside(pos, 0)) {
                LAST_INSIDE.put(player.getUUID(), new Stood(level.dimension(), pos));
            }
        }
    }

    private static boolean walkedThroughWall(Zone zone, @Nullable Stood last, Entity body) {
        return last != null && last.pos().distanceToSqr(body.position()) < TELEPORTED * TELEPORTED
                && zone.crossed(last.pos(), body.position(), body.getBbHeight());
    }

    public static boolean onFlatWall(Entity entity) {
        Zone zone = of(entity.level());
        return zone != null && zone.holdsUp(entity.position(), entity.getBbWidth() / 2);
    }

    public static boolean building(Entity entity) {
        return entity instanceof Player player ? player.isCreative()
                : entity.getPassengers().stream().allMatch(passenger -> !(passenger instanceof Player player) || player.isCreative());
    }

    static void putBack(ServerLevel level, ServerPlayer player, Entity body, Zone zone, @Nullable Stood last) {
        Vec3 pos = body.position();
        Zone copy = zone.near(pos.x, pos.z);
        Vec3 back = last != null && last.dimension() == level.dimension() ? last.pos() : copy.standOn(copy.arrival());
        body.setDeltaMovement(Vec3.ZERO);
        if (body == player) player.connection.teleport(back.x, back.y, back.z, player.getYRot(), player.getXRot());
        else body.teleportTo(back.x, back.y, back.z);
        body.hurtMarked = true;
    }
}
