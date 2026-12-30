package dev.hyperspacewormholes.hyperspace;

import com.google.common.collect.Lists;
import java.util.*;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.*;
import net.minecraft.resources.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;

public class WorldData extends SavedData {
    public final Map<UUID, Trip> trips = new HashMap<>();
    public final List<Distortions.Distortion> distortions = new ArrayList<>();
    public final List<LostItems.Door> lostItems = new ArrayList<>();

    public final Map<Integer, Zones.Zone> zones = new HashMap<>();
    public final Map<Integer, CompoundTag> tasks = new HashMap<>();

    public static class Trip {
        // Everyone who isn't on a trip shares this one. Never set anything on it
        public static final Trip NONE = new Trip();

        ResourceKey<Level> dim;
        double x, y, z;
        float yaw;

        int ticksLeft;
        int rarity;
        int shinyRolls;
        int stars;
        int island = -1;
        List<String> types = new ArrayList<>();
        boolean megaPending;
        boolean legendaryPending;
        boolean legendaryDone;
        boolean splice;
        boolean hoopa;
        String megaSpecies = "";
        String legendarySpecies = "";
        float legendaryChance;
        float alphaChance = DonutBoosts.ALPHA_CHANCE;
        float legendaryShinyChance;
        float legendaryAlphaChance;
        DonutPowers powers = DonutPowers.NONE;
        long poolSeed;

        private static Trip load(CompoundTag tag) {
            Trip trip = new Trip();
            trip.dim = ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(tag.getString("dim")));
            trip.x = tag.getDouble("x");
            trip.y = tag.getDouble("y");
            trip.z = tag.getDouble("z");
            trip.yaw = tag.getFloat("yaw");
            trip.stars = tag.getInt("stars");
            trip.island = tag.contains("island") ? tag.getInt("island") : -1;
            trip.splice = tag.getBoolean("splice");
            return trip;
        }

        private CompoundTag save(UUID player) {
            CompoundTag tag = new CompoundTag();
            tag.putUUID("player", player);
            tag.putString("dim", dim.location().toString());
            tag.putDouble("x", x);
            tag.putDouble("y", y);
            tag.putDouble("z", z);
            tag.putFloat("yaw", yaw);
            tag.putInt("stars", stars);
            tag.putInt("island", island);
            tag.putBoolean("splice", splice);
            return tag;
        }

        int getStarsOrOne() {
            return Math.max(1, stars);
        }

        List<String> getTypesOrGhost() {
            return types.isEmpty() ? List.of("ghost") : types;
        }

        Vec3 base() {
            return new Vec3(x, y, z);
        }

        Vec3 getFacing() {
            return new Vec3(Math.sin(Math.toRadians(yaw)), 0, -Math.cos(Math.toRadians(yaw)));
        }
    }

    public static WorldData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(WorldData::new, WorldData::load, null), Hyperspace.MOD_ID);
    }

    public static Trip trip(ServerPlayer player) {
        return get(player.server).trips.getOrDefault(player.getUUID(), Trip.NONE);
    }

    private static WorldData load(CompoundTag tag, HolderLookup.Provider registries) {
        WorldData data = new WorldData();
        for (CompoundTag trip : getTags(tag, "trips")) data.trips.put(trip.getUUID("player"), Trip.load(trip));
        for (CompoundTag distortion : getTags(tag, "distortions")) data.distortions.add(Distortions.Distortion.load(distortion));
        for (CompoundTag door : getTags(tag, "lost")) data.lostItems.add(LostItems.Door.load(door));
        return data;
    }

    private static List<CompoundTag> getTags(CompoundTag tag, String key) {
        return Lists.transform(tag.getList(key, Tag.TAG_COMPOUND), saved -> (CompoundTag) saved);
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag tripList = new ListTag();
        ListTag distortionList = new ListTag();
        ListTag lostList = new ListTag();
        trips.forEach((player, trip) -> tripList.add(trip.save(player)));
        distortions.forEach(distortion -> distortionList.add(distortion.save()));
        lostItems.forEach(door -> lostList.add(door.save()));
        tag.put("trips", tripList);
        tag.put("distortions", distortionList);
        tag.put("lost", lostList);
        return tag;
    }
}
