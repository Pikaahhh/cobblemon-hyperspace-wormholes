package dev.hyperspacewormholes.hyperspace;

import dev.hyperspacewormholes.wormholes.Wormholes;
import java.util.*;
import java.util.stream.Collectors;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.minecraft.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;

public class Portals {
    private static final int OPEN_TICKS = 300;
    private static final int COOLDOWN_TICKS = 40;
    private static final double HEIGHT = 2.5, WIDTH = 2.2;
    private static final double LIFT = 0.25;
    private static final String LABEL_TAG = "hyperspace_wormholes_portal";

    private static final List<Entry> entries = new ArrayList<>();
    private static final Map<Integer, ReturnPortal> returnPortals = new HashMap<>();
    private static final Map<UUID, Integer> cooldowns = new HashMap<>();
    private static int ticks;

    public static class Entry {
        ServerLevel level;
        Vec3 base, normal;
        int ticksLeft = OPEN_TICKS;
        int endsAt = -1; // When the trip ends, -1 until the first player goes in
        int stars;
        int rarity;
        int shinyRolls;
        int seconds;
        int island;
        List<String> types;
        String legendary, mega;
        float legendaryChance;
        float alphaChance;
        float legendaryShinyChance;
        float legendaryAlphaChance;
        DonutPowers powers;
        long poolSeed;
        boolean splice;
        boolean hoopa;
        UUID openedBy;
        Rift rift;
        Display.TextDisplay label;
        final Set<UUID> enteredPlayers = new HashSet<>();
    }

    private record ReturnPortal(Vec3 base, Vec3 normal, Rift rift) {}

    public static void register() {
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            entries.clear();
            returnPortals.clear();
        });
        ServerTickEvents.END_SERVER_TICK.register(Portals::tick);
        Scenes.removeLeftovers(LABEL_TAG);
    }

    public static boolean grounded(Level level, Vec3 base) {
        return !level.noCollision(new AABB(base.add(-0.3, -1, -0.3), base.add(0.3, -1.0E-3, 0.3)));
    }

    public static boolean fits(Level level, Vec3 portalBase, Vec3 normal) {
        return level.noCollision(getBox(portalBase, normal));
    }

    private static AABB getBox(Vec3 portalBase, Vec3 normal) {
        Vec3 base = portalBase.add(0, LIFT, 0);
        Vec3 side = new Vec3(-normal.z, 0, normal.x).scale(WIDTH / 2);
        return new AABB(base.add(side).add(normal.scale(0.2)),
                base.subtract(side).subtract(normal.scale(0.2)).add(0, HEIGHT, 0));
    }

    static boolean isAimingAtReturnPortal(ServerPlayer player) {
        Vec3 eye = player.getEyePosition();
        Vec3 reach = eye.add(player.getLookAngle().scale(player.blockInteractionRange()));
        ClipContext line = new ClipContext(eye, reach, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player);
        Vec3 end = player.level().clip(line).getLocation();
        return returnPortals.values().stream().anyMatch(portal -> getBox(portal.base, portal.normal).clip(eye, end).isPresent());
    }

    public static boolean isOpenAt(ServerLevel level, Vec3 base) {
        return entries.stream().anyMatch(portal -> portal.level == level && portal.base.distanceToSqr(base) < 1
                && !portal.rift.isRemoved() && portal.rift.getEndTime() == 0);
    }

    public static boolean hasPortalTo(int island) {
        return entries.stream().anyMatch(portal -> portal.island == island);
    }

    static boolean open(ServerPlayer player, ItemStack donut, Vec3 base, Vec3 normal, int stars, List<String> types, int seconds,
                        String legendary, String mega, boolean splice, boolean hoopa) {
        ServerLevel level = player.serverLevel();
        RandomSource random = player.getRandom();
        Entry portal = new Entry();
        portal.level = level;
        portal.normal = normal;
        portal.base = base;
        portal.stars = stars;
        portal.rarity = DonutBoosts.getRarity(donut);
        portal.shinyRolls = DonutBoosts.getShinyRolls(donut);
        portal.seconds = seconds;
        portal.splice = splice;
        portal.hoopa = hoopa;
        portal.openedBy = player.getUUID();
        portal.alphaChance = DonutBoosts.getAlphaChance(donut);
        portal.powers = DonutPowers.of(DonutBoosts.getIngredients(donut));
        portal.legendaryShinyChance = DonutBoosts.getLegendaryShinyChance(donut);
        portal.legendaryAlphaChance = DonutBoosts.getLegendaryAlphaChance(donut);
        if (!hoopa) {
            portal.legendary = legendary != null ? legendary : DonutBoosts.getLegendary(donut);
            portal.mega = mega != null ? mega : DonutBoosts.getMega(donut);
            boolean legendariesEnabled = player.server.getGameRules().getBoolean(Wormholes.ENABLE_LEGENDARY_HYPERSPACE);
            if (legendariesEnabled) portal.legendaryChance = DonutBoosts.getLegendaryChance(stars);
        }

        if (portal.legendary == null && random.nextFloat() < portal.legendaryChance) portal.legendary = DonutBoosts.RANDOM;
        portal.poolSeed = Distortions.getPoolSeed(level, base, random);
        portal.types = types.isEmpty() ? List.of(Util.getRandom(DonutBerries.TYPES, random)) : List.copyOf(types);
        if (DonutBoosts.RANDOM.equals(portal.legendary)) {
            SpawnEntry legend = LegendaryPool.pick(portal.types, player, random);
            if (legend != null) portal.legendary = legend.getName();
        }

        Set<Integer> busy = new HashSet<>();
        for (WorldData.Trip trip : WorldData.get(player.server).trips.values()) busy.add(trip.island);
        for (Entry other : entries) busy.add(other.island);
        portal.island = Zones.build(player, base, normal, busy, hoopa);
        if (portal.island < 0) return false;

        portal.rift = Rift.spawnPortal(level, base, normal, splice);
        portal.label = new Display.TextDisplay(EntityType.TEXT_DISPLAY, level);
        portal.label.setPos(base.x, base.y + LIFT + HEIGHT + 0.35, base.z);
        portal.label.setBillboardConstraints(Display.BillboardConstraints.CENTER);
        updateLabel(portal);
        Scenes.spawn(level, portal.label, LABEL_TAG);
        entries.add(portal);
        return true;
    }

    private static void tick(MinecraftServer server) {
        ticks++;
        cooldowns.replaceAll((id, left) -> left - 1);
        cooldowns.values().removeIf(left -> left <= 0);
        for (Entry portal : List.copyOf(entries)) tickEntrance(server, portal);
        ServerLevel hyperspace = server.getLevel(Hyperspace.HYPERSPACE);
        if (hyperspace != null) tickExits(hyperspace, WorldData.get(server).trips);
    }

    private static void tickEntrance(MinecraftServer server, Entry portal) {
        portal.ticksLeft--;
        if (ticks % 80 == 0) playHum(portal.level, portal.base);
        if (portal.ticksLeft % 20 == 0) updateLabel(portal);
        List<ServerPlayer> players = new ArrayList<>(portal.level.players());
        players.sort(Comparator.comparing(player -> !player.getUUID().equals(portal.openedBy)));
        for (ServerPlayer player : players) {
            UUID id = player.getUUID();
            if (player.isSpectator() || portal.enteredPlayers.contains(id) || cooldowns.containsKey(id)) continue;
            if (!portal.rift.isOpen() || !isInside(portal.base, portal.normal, player) || !Trips.enter(player, portal)) continue;
            portal.enteredPlayers.add(id);
            cooldowns.put(id, COOLDOWN_TICKS);
        }

        if (portal.ticksLeft > 0) return;
        if (!LostItems.takeOverRift(portal.level, portal.base, portal.rift)) portal.rift.end();
        Scenes.remove(portal.label);
        // The label comes back as a new entity when its chunk reloads
        if (portal.level.getEntity(portal.label.getUUID()) instanceof Display.TextDisplay label) label.discard();
        entries.remove(portal);
        Trips.closeIslandIfEmpty(server, portal.island);
    }

    private static void tickExits(ServerLevel hyperspace, Map<UUID, WorldData.Trip> trips) {
        List<ServerPlayer> visitors = hyperspace.getPlayers(player -> trips.containsKey(player.getUUID()));
        Set<Integer> occupied = visitors.stream().map(player -> trips.get(player.getUUID()).island).filter(Zones::isZone)
                .collect(Collectors.toSet());
        returnPortals.entrySet().removeIf(entry -> {
            if (occupied.contains(entry.getKey())) return false;
            entry.getValue().rift.end();
            return true;
        });
        for (int island : occupied) {
            ReturnPortal portal = returnPortals.computeIfAbsent(island, id -> openReturnPortal(hyperspace, id, trips));
            portal.rift.setLocked(HoopaEvent.isPortalLocked(island));
        }
        if (ticks % 80 == 40) returnPortals.values().forEach(portal -> playHum(hyperspace, portal.base));

        for (ServerPlayer player : visitors) {
            if (cooldowns.containsKey(player.getUUID())) continue;
            int island = trips.get(player.getUUID()).island;
            ReturnPortal portal = returnPortals.get(island);
            boolean inPortal = portal != null && !HoopaEvent.isPortalLocked(island) && isInside(portal.base, portal.normal, player);
            if (Trips.isInArrivalPortal(player, inPortal) || !inPortal) continue;
            cooldowns.put(player.getUUID(), COOLDOWN_TICKS);
            Trips.leave(player, true);
        }
    }

    private static ReturnPortal openReturnPortal(ServerLevel hyperspace, int island, Map<UUID, WorldData.Trip> trips) {
        Zones.Zone zone = Zones.get(island);
        Vec3 base = zone.getPortalPos();
        Vec3 normal = zone.getPortalNormal();
        boolean splice = trips.values().stream().anyMatch(trip -> trip.island == island && trip.splice);
        if (HoopaEvent.isRunning(island)) splice = false;
        return new ReturnPortal(base, normal, Rift.spawnPortal(hyperspace, base, normal, splice));
    }

    private static void playHum(ServerLevel level, Vec3 base) {
        float pitch = 0.8f + level.getRandom().nextFloat() * 0.4f;
        level.playSound(null, base.x, base.y + LIFT + HEIGHT / 2, base.z, SoundEvents.PORTAL_AMBIENT, SoundSource.BLOCKS, 0.5f, pitch);
    }

    private static void updateLabel(Entry portal) {
        portal.label.setText(Component.literal("Closes in " + (portal.ticksLeft + 19) / 20 + "s").withStyle(ChatFormatting.GOLD));
    }

    private static boolean isInside(Vec3 base, Vec3 normal, ServerPlayer player) {
        Vec3 offset = player.position().subtract(base);
        double forward = offset.x * normal.x + offset.z * normal.z;
        double sideways = -offset.x * normal.z + offset.z * normal.x;
        return Math.abs(forward) < 0.5 && Math.abs(sideways) < WIDTH / 2 && offset.y > -0.6 && offset.y < HEIGHT - 0.5;
    }
}
