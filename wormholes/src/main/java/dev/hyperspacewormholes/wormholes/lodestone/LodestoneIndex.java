package dev.hyperspacewormholes.wormholes.lodestone;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.hyperspacewormholes.wormholes.Wormholes;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.Nullable;

// Every named lodestone, the wormholes need them even when their chunks aren't loaded
public class LodestoneIndex extends SavedData {
    record Entry(GlobalPos globalPos, String name) {
        static final Codec<Entry> CODEC = RecordCodecBuilder.create(i -> i.group(
                GlobalPos.MAP_CODEC.forGetter(Entry::globalPos),
                Codec.STRING.fieldOf("name").forGetter(Entry::name)).apply(i, Entry::new));
    }

    private static final Codec<LodestoneIndex> CODEC = Entry.CODEC.listOf().fieldOf("lodestones").codec()
            .xmap(LodestoneIndex::new, LodestoneIndex::getEntries);

    private final Map<GlobalPos, String> names = new HashMap<>();

    private LodestoneIndex(List<Entry> entries) {
        entries.forEach(entry -> names.put(entry.globalPos(), entry.name()));
    }

    static LodestoneIndex get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(() -> new LodestoneIndex(List.of()),
                (tag, registries) -> CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow(), null), Wormholes.MOD_ID + "_lodestones");
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        return (CompoundTag) CODEC.encode(this, NbtOps.INSTANCE, tag).getOrThrow();
    }

    private List<Entry> getEntries() {
        return names.entrySet().stream().map(e -> new Entry(e.getKey(), e.getValue())).toList();
    }

    void set(GlobalPos globalPos, @Nullable Component name) {
        if (name == null) remove(globalPos);
        else if (!name.getString().equals(names.put(globalPos, name.getString()))) setDirty();
    }

    void remove(GlobalPos globalPos) {
        if (names.remove(globalPos) != null) setDirty();
    }

    List<Entry> refreshEntries(MinecraftServer server) {
        return getEntries().stream().filter(entry -> {
            ServerLevel level = server.getLevel(entry.globalPos.dimension());
            if (level == null) return false;
            boolean gone = level.isLoaded(entry.globalPos.pos()) && !Lodestones.isNamed(level, entry.globalPos.pos());
            if (gone) remove(entry.globalPos);
            return !gone;
        }).toList();
    }
}
