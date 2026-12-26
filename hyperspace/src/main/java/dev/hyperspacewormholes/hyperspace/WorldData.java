package dev.hyperspacewormholes.hyperspace;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Saves everyone's trips, plus the islands, tasks, distortions and lost items. */
public class WorldData extends SavedData {
    public final Map<UUID, Trip> trips = new HashMap<>();
    public final Map<Integer, Zones.Zone> zones = new HashMap<>();
    public final Map<Integer, CompoundTag> tasks = new HashMap<>();
    public final List<Distortions.Distortion> distortions = new ArrayList<>();
    public final List<LostItems.Door> lost = new ArrayList<>();

    public static class Trip {
        ResourceKey<Level> dim;
        double x, y, z;
        float yaw, pitch;
        int ticksLeft, rarity, shiny, stars;
        List<String> types = new ArrayList<>();
        boolean megaPending, legendaryPending, legendaryDone, splice, hoopa;
        String megaSpecies, legendarySpecies;
        float legendaryChance, alphaChance = DonutBoosts.ALPHA_CHANCE, legendaryShiny, legendaryAlpha;
        DonutPowers powers = DonutPowers.NONE;
        long poolSeed;
        int island = -1;
    }

    public static WorldData get(MinecraftServer server) {
        return server.overworld().getDataStorage()
                .computeIfAbsent(new Factory<>(WorldData::new, WorldData::load, null), Hyperspace.MOD_ID);
    }

    private static WorldData load(CompoundTag tag, HolderLookup.Provider registries) {
        WorldData data = new WorldData();
        ListTag list = tag.getList("trips", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag tripTag = list.getCompound(i);
            Trip trip = new Trip();
            trip.dim = ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(tripTag.getString("dim")));
            trip.x = tripTag.getDouble("x");
            trip.y = tripTag.getDouble("y");
            trip.z = tripTag.getDouble("z");
            trip.yaw = tripTag.getFloat("yaw");
            trip.pitch = tripTag.getFloat("pitch");
            trip.ticksLeft = tripTag.getInt("ticks");
            ListTag types = tripTag.getList("types", Tag.TAG_STRING);
            for (int j = 0; j < types.size(); j++) trip.types.add(types.getString(j));
            trip.rarity = tripTag.getInt("rarity");
            trip.shiny = tripTag.contains("shiny") ? tripTag.getInt("shiny") : DonutBoosts.shinyRolls(trip.rarity);
            trip.stars = tripTag.getInt("stars");
            trip.megaPending = tripTag.getBoolean("mega");
            trip.megaSpecies = tripTag.contains("megaSpecies") ? tripTag.getString("megaSpecies") : null;
            trip.legendaryPending = tripTag.getBoolean("legendary");
            trip.legendarySpecies = tripTag.contains("legendSpecies") ? tripTag.getString("legendSpecies") : null;
            trip.legendaryDone = tripTag.getBoolean("legendDone");
            float defaultChance = trip.stars >= 5 ? DonutBoosts.LEGENDARY_CHANCE : 0f;
            trip.legendaryChance = tripTag.contains("legendChance") ? tripTag.getFloat("legendChance") : defaultChance;
            trip.alphaChance = tripTag.contains("alpha") ? tripTag.getFloat("alpha") : DonutBoosts.ALPHA_CHANCE;
            trip.powers = DonutPowers.load(tripTag.getIntArray("powers"));
            trip.poolSeed = tripTag.getLong("poolSeed");
            trip.legendaryShiny = tripTag.getFloat("legendShiny");
            trip.legendaryAlpha = tripTag.getFloat("legendAlpha");
            trip.island = tripTag.contains("island") ? tripTag.getInt("island") : -1;
            trip.splice = tripTag.getBoolean("splice");
            trip.hoopa = tripTag.getBoolean("hoopa");
            data.trips.put(tripTag.getUUID("player"), trip);
        }

        ListTag zones = tag.getList("zones", Tag.TAG_COMPOUND);
        for (int i = 0; i < zones.size(); i++) {
            CompoundTag zoneTag = zones.getCompound(i);
            data.zones.put(zoneTag.getInt("slot"), Zones.Zone.load(zoneTag));
        }
        CompoundTag tasks = tag.getCompound("tasks");
        for (String key : tasks.getAllKeys()) data.tasks.put(Integer.parseInt(key), tasks.getCompound(key));
        ListTag distortions = tag.getList("distortions", Tag.TAG_COMPOUND);
        for (int i = 0; i < distortions.size(); i++) {
            data.distortions.add(Distortions.Distortion.load(distortions.getCompound(i)));
        }
        ListTag lost = tag.getList("lost", Tag.TAG_COMPOUND);
        for (int i = 0; i < lost.size(); i++) data.lost.add(LostItems.Door.load(lost.getCompound(i)));
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (Map.Entry<UUID, Trip> entry : trips.entrySet()) {
            Trip trip = entry.getValue();
            CompoundTag tripTag = new CompoundTag();
            tripTag.putUUID("player", entry.getKey());
            tripTag.putString("dim", trip.dim.location().toString());
            tripTag.putDouble("x", trip.x);
            tripTag.putDouble("y", trip.y);
            tripTag.putDouble("z", trip.z);
            tripTag.putFloat("yaw", trip.yaw);
            tripTag.putFloat("pitch", trip.pitch);
            tripTag.putInt("ticks", trip.ticksLeft);
            ListTag types = new ListTag();
            for (String type : trip.types) types.add(StringTag.valueOf(type));
            tripTag.put("types", types);
            tripTag.putInt("rarity", trip.rarity);
            tripTag.putInt("shiny", trip.shiny);
            tripTag.putInt("stars", trip.stars);
            tripTag.putBoolean("mega", trip.megaPending);
            if (trip.megaSpecies != null) tripTag.putString("megaSpecies", trip.megaSpecies);
            tripTag.putBoolean("legendary", trip.legendaryPending);
            if (trip.legendarySpecies != null) tripTag.putString("legendSpecies", trip.legendarySpecies);
            tripTag.putBoolean("legendDone", trip.legendaryDone);
            tripTag.putFloat("legendChance", trip.legendaryChance);
            tripTag.putFloat("alpha", trip.alphaChance);
            tripTag.putIntArray("powers", trip.powers.saved());
            tripTag.putLong("poolSeed", trip.poolSeed);
            tripTag.putFloat("legendShiny", trip.legendaryShiny);
            tripTag.putFloat("legendAlpha", trip.legendaryAlpha);
            tripTag.putInt("island", trip.island);
            if (trip.splice) tripTag.putBoolean("splice", true);
            if (trip.hoopa) tripTag.putBoolean("hoopa", true);
            list.add(tripTag);
        }
        tag.put("trips", list);

        ListTag zoneList = new ListTag();
        for (Map.Entry<Integer, Zones.Zone> entry : zones.entrySet()) {
            CompoundTag zoneTag = entry.getValue().save();
            zoneTag.putInt("slot", entry.getKey());
            zoneList.add(zoneTag);
        }
        tag.put("zones", zoneList);
        CompoundTag taskTag = new CompoundTag();
        for (Map.Entry<Integer, CompoundTag> entry : tasks.entrySet()) {
            taskTag.put(String.valueOf(entry.getKey()), entry.getValue());
        }
        tag.put("tasks", taskTag);
        ListTag distortionList = new ListTag();
        for (Distortions.Distortion distortion : distortions) distortionList.add(distortion.save());
        tag.put("distortions", distortionList);
        ListTag lostList = new ListTag();
        for (LostItems.Door door : lost) lostList.add(door.save());
        tag.put("lost", lostList);
        return tag;
    }
}
