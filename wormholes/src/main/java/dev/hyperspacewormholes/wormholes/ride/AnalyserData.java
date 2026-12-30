package dev.hyperspacewormholes.wormholes.ride;

import dev.hyperspacewormholes.wormholes.*;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.*;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.*;
import net.minecraft.world.level.saveddata.SavedData;

// The core is the type gem or Cosmic Jar that picks the Pokemon. The partner is the blaze powder or golden apple that
// goes with it
final class AnalyserData extends SavedData {
    private static final TagKey<Item> TYPE_GEMS = TagKey.create(Registries.ITEM,
            ResourceLocation.fromNamespaceAndPath("cobblemon", "type_gems"));
    private static final SavedData.Factory<AnalyserData> FACTORY =
            new SavedData.Factory<>(AnalyserData::new, AnalyserData::load, null);
    final Map<Long, MachineContents> contents = new HashMap<>();
    final Map<Long, Long> overheatedUntil = new HashMap<>();
    final Map<Long, Long> errorUntil = new HashMap<>();
    final Map<Long, MonitorPower> monitorPower = new HashMap<>();

    enum Recipe { NONE, BLAZE, COSMOG }

    static final class MachineContents {
        ItemStack core = ItemStack.EMPTY;
        ItemStack partner = ItemStack.EMPTY;
        boolean partnerAddedLast;

        boolean isEmpty() {
            return core.isEmpty() && partner.isEmpty();
        }

        boolean hasRoomFor(ItemStack stack, boolean isCore) {
            if (isCore) return core.isEmpty() && (partner.isEmpty() || findRecipe(stack, partner) != Recipe.NONE);
            return partner.isEmpty() && (core.isEmpty() || findRecipe(core, stack) != Recipe.NONE);
        }

        Recipe getRecipe() {
            return findRecipe(core, partner);
        }

        String getTypeName() {
            if (getRecipe() == Recipe.COSMOG) return "psychic";
            return BuiltInRegistries.ITEM.getKey(core.getItem()).getPath().replaceFirst("_gem$", "");
        }
    }

    static final class MonitorPower {
        int batteries;
        int charges;
        int batteriesUsed;

        MonitorPower(int batteries, int charges, int used) {
            this.batteries = batteries;
            this.charges = charges;
            this.batteriesUsed = used;
        }
    }

    static boolean isCore(ItemStack stack) {
        return stack.is(TYPE_GEMS) || stack.is(CosmicJar.ITEM.get());
    }

    private static Recipe findRecipe(ItemStack core, ItemStack partner) {
        if (core.is(TYPE_GEMS) && partner.is(Items.BLAZE_POWDER)) return Recipe.BLAZE;
        boolean cosmog = core.is(CosmicJar.ITEM.get()) && partner.is(Items.GOLDEN_APPLE) && GameplayConfig.get().cosmogSummon;
        if (cosmog) return Recipe.COSMOG;
        return Recipe.NONE;
    }

    static AnalyserData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(FACTORY, "hyperspace_wormholes_cloning");
    }

    MachineContents getContents(BlockPos pos) {
        return contents.getOrDefault(pos.asLong(), new MachineContents());
    }

    MonitorPower getPower(BlockPos monitor) {
        return monitorPower.getOrDefault(monitor.asLong(), new MonitorPower(0, 0, 0));
    }

    private static AnalyserData load(CompoundTag tag, HolderLookup.Provider registries) {
        AnalyserData data = new AnalyserData();
        for (Tag entry : tag.getList("Devices", Tag.TAG_COMPOUND)) {
            CompoundTag entryTag = (CompoundTag) entry;
            MachineContents contents = new MachineContents();
            contents.core = ItemStack.parseOptional(registries, entryTag.getCompound("Core"));
            contents.partner = ItemStack.parseOptional(registries, entryTag.getCompound("Partner"));
            // Older saves only have the gem's id
            if (entryTag.contains("Gem")) {
                ResourceLocation gem = ResourceLocation.tryParse(entryTag.getString("Gem"));
                contents.core = new ItemStack(BuiltInRegistries.ITEM.get(gem));
            }
            contents.partnerAddedLast = entryTag.getBoolean("PartnerLast");
            data.contents.put(entryTag.getLong("Pos"), contents);
        }
        for (Tag entry : tag.getList("Overheated", Tag.TAG_COMPOUND)) {
            CompoundTag overheated = (CompoundTag) entry;
            data.overheatedUntil.put(overheated.getLong("Pos"), overheated.getLong("Until"));
        }
        // Saves from before batteries
        for (long pos : tag.getLongArray("Charged")) data.monitorPower.put(pos, new MonitorPower(0, 1, 0));
        for (Tag entry : tag.getList("Monitors", Tag.TAG_COMPOUND)) {
            CompoundTag monitor = (CompoundTag) entry;
            data.monitorPower.put(monitor.getLong("Pos"),
                    new MonitorPower(monitor.getInt("Batteries"), monitor.getInt("Charges"), monitor.getInt("Used")));
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag contentsList = new ListTag();
        ListTag overheatedList = new ListTag();
        ListTag monitorList = new ListTag();
        contents.forEach((pos, machine) -> {
            if (machine.isEmpty()) return;
            CompoundTag entry = new CompoundTag();
            entry.putLong("Pos", pos);
            if (!machine.core.isEmpty()) entry.put("Core", machine.core.save(registries));
            if (!machine.partner.isEmpty()) entry.put("Partner", machine.partner.save(registries));
            entry.putBoolean("PartnerLast", machine.partnerAddedLast);
            contentsList.add(entry);
        });
        overheatedUntil.forEach((pos, until) -> {
            CompoundTag entry = new CompoundTag();
            entry.putLong("Pos", pos);
            entry.putLong("Until", until);
            overheatedList.add(entry);
        });
        monitorPower.forEach((pos, power) -> {
            CompoundTag entry = new CompoundTag();
            entry.putLong("Pos", pos);
            entry.putInt("Batteries", power.batteries);
            entry.putInt("Charges", power.charges);
            entry.putInt("Used", power.batteriesUsed);
            monitorList.add(entry);
        });
        tag.put("Devices", contentsList);
        tag.put("Overheated", overheatedList);
        tag.put("Monitors", monitorList);
        return tag;
    }
}
