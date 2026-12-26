package dev.hyperspacewormholes.wormholes.ride;

import com.google.common.base.Suppliers;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.hyperspacewormholes.wormholes.Wormholes;
import dev.hyperspacewormholes.Packets;
import dev.hyperspacewormholes.wormholes.network.UltraWorldsPayload;
import dev.hyperspacewormholes.wormholes.world.Wall;
import dev.hyperspacewormholes.wormholes.world.Zone;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Supplier;
import java.util.zip.CRC32;

/** Loads the Ultra Beast worlds that datapacks add or change, and sends them to players. */
public final class UltraWorlds {
    static final String DIRECTORY = "hyperspace_wormholes/ultra_worlds";
    private static final int WORMHOLE_BEHIND = 12;
    private static final int FLOOR_REACH = 16;
    private static final int PLACE_FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    private static volatile Map<ResourceKey<Level>, World> loaded = Map.of(), ours = Map.of();

    record World(ResourceLocation id, JsonObject json, Supplier<Zone> made, List<UltraWorldBosses.Spot> bosses,
                 @Nullable ResourceLocation build, BlockPos buildAt) {
        Zone zone() {
            return made.get();
        }

        ResourceKey<Level> dimension() {
            return ResourceKey.create(Registries.DIMENSION, id);
        }
    }

    private UltraWorlds() {}

    public static void register() {
        Packets.toClient(UltraWorldsPayload.TYPE, UltraWorldsPayload.CODEC);
        NeoForge.EVENT_BUS.addListener((ServerAboutToStartEvent event) -> read(event.getServer()));
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent event) -> prepare(event.getServer()));
        NeoForge.EVENT_BUS.addListener((OnDatapackSyncEvent event) -> {
            if (event.getPlayer() != null) return;
            MinecraftServer server = event.getPlayerList().getServer();
            read(server);
            prepare(server);
            sync(server);
        });
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> {
            UltraWorldCommand.tick(event.getServer());
            UltraWorldBosses.tick(event.getServer());
        });
        Wormholes.onEntityLoad(UltraWorldBosses::onLoad);
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> {
            receive(Map.of());
            UltraWorldBosses.clear();
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent event) ->
                PacketDistributor.sendToPlayer((ServerPlayer) event.getEntity(), payload()));
    }

    public static List<ResourceKey<Level>> all() {
        return List.copyOf(loaded.keySet());
    }

    public static boolean has(ResourceKey<Level> dimension) {
        return loaded.containsKey(dimension);
    }

    public static @Nullable Zone zone(ResourceKey<Level> dimension) {
        World world = loaded.get(dimension);
        return world == null ? null : world.zone();
    }

    static boolean walled(Level level) {
        Zone zone = zone(level.dimension());
        return zone != null && !zone.walls().isEmpty() && !zone.closed();
    }

    static @Nullable Zone ours(ResourceKey<Level> dimension) {
        World world = ours.get(dimension);
        return world == null ? null : world.zone();
    }

    static @Nullable World get(ResourceKey<Level> dimension) {
        return loaded.get(dimension);
    }

    public static void receive(Map<ResourceLocation, String> files) {
        Map<ResourceKey<Level>, World> worlds = new HashMap<>();
        files.forEach((id, json) -> {
            World world = parse(id, JsonParser.parseString(json).getAsJsonObject());
            worlds.put(world.dimension(), world);
        });
        set(worlds);
    }

    private static void set(Map<ResourceKey<Level>, World> worlds) {
        Map<ResourceKey<Level>, World> own = new HashMap<>(worlds), others = new HashMap<>(worlds);
        own.keySet().removeIf(world -> !UltraZones.isBuiltIn(world));
        others.keySet().removeIf(UltraZones::isBuiltIn);
        ours = Map.copyOf(own);
        loaded = Map.copyOf(others);
    }

    static void change(MinecraftServer server, World world) {
        Map<ResourceKey<Level>, World> worlds = new HashMap<>(loaded);
        worlds.put(world.dimension(), world);
        loaded = Map.copyOf(worlds);
        sync(server);
    }

    private static void sync(MinecraftServer server) {
        UltraWorldsPayload payload = payload();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) PacketDistributor.sendToPlayer(player, payload);
    }

    private static UltraWorldsPayload payload() {
        Map<ResourceLocation, String> files = new HashMap<>();
        loaded.values().forEach(world -> files.put(world.id(), world.json().toString()));
        ours.values().forEach(world -> files.put(world.id(), world.json().toString()));
        return new UltraWorldsPayload(files);
    }

    private static void read(MinecraftServer server) {
        Map<ResourceKey<Level>, World> worlds = new HashMap<>();
        Map<ResourceLocation, Resource> files = new TreeMap<>(server.getResourceManager()
                .listResources(DIRECTORY, file -> file.getPath().endsWith(".json")));
        for (Map.Entry<ResourceLocation, Resource> entry : files.entrySet()) {
            ResourceLocation file = entry.getKey();
            String path = file.getPath();
            ResourceLocation id = file.withPath(path.substring(DIRECTORY.length() + 1, path.length() - ".json".length()));
            try (Reader reader = entry.getValue().openAsReader()) {
                World world = parse(id, JsonParser.parseReader(reader).getAsJsonObject());
                worlds.put(world.dimension(), world);
                if (!world.bosses().isEmpty() && UltraZones.isBuiltIn(world.dimension())) {
                    Wormholes.LOGGER.warn("The bosses in {} won't be used, as they only work in custom worlds", file);
                }
            } catch (IOException | RuntimeException e) {
                Wormholes.LOGGER.error("Skipping Ultra Beast world file {} from {}: {}",
                        file, entry.getValue().sourcePackId(), e.getMessage());
            }
        }
        set(worlds);
        UltraWorldBosses.retry();
        if (loaded.isEmpty()) return;
        Wormholes.LOGGER.info("Loaded Ultra Beast worlds from datapacks: {}",
                loaded.keySet().stream().map(ResourceKey::location).toList());
    }

    static World parse(ResourceLocation id, JsonObject json) {
        boolean own = UltraZones.isBuiltIn(ResourceKey.create(Registries.DIMENSION, id));
        if (!own && (id.getNamespace().equals(ResourceLocation.DEFAULT_NAMESPACE) || id.getNamespace().equals(Wormholes.MOD_ID))) {
            throw new IllegalArgumentException("there's no Ultra Beast world called " + id);
        }
        Vec3 arrival = position(json, "arrival");
        if (arrival == null) throw new IllegalArgumentException("no arrival");
        float facing = json.has("facing") ? Mth.wrapDegrees(json.get("facing").getAsFloat()) : 0;
        Vec3 beast = position(json, "ultra_beast"), wormhole = position(json, "wormhole");
        if (wormhole == null) wormhole = arrival.subtract(Vec3.directionFromRotation(0, facing).scale(WORMHOLE_BEHIND));
        float towards = json.has("wormhole_facing") ? Mth.wrapDegrees(json.get("wormhole_facing").getAsFloat())
                : (float) (Mth.atan2(-(arrival.x - wormhole.x), arrival.z - wormhole.z) * Mth.RAD_TO_DEG);
        float radius = WormholeDestinations.EXIT_RADIUS;
        Zone.Exit exit = new Zone.Exit(wormhole.add(0, radius, 0), towards, RiderArrival.EXIT_PITCH, radius);
        List<Wall> walls = new ArrayList<>();
        if (json.has("walls")) {
            for (JsonElement wall : json.getAsJsonArray("walls")) walls.add(wall(wall.getAsJsonObject()));
        }
        Vec3 hole = wormhole;
        Supplier<Zone> zone = own ? Suppliers.memoize(() -> UltraZones.builtIn(ResourceKey.create(Registries.DIMENSION, id))
                .with(arrival, facing, beast, hole, towards, walls))
                : Suppliers.ofInstance(Zone.open(arrival, facing, beast, exit, walls));
        ResourceLocation build = null;
        BlockPos buildAt = BlockPos.ZERO;
        if (json.has("build")) {
            JsonObject placed = json.getAsJsonObject("build");
            build = ResourceLocation.parse(placed.get("structure").getAsString());
            Vec3 at = position(placed, "position");
            if (at == null) throw new IllegalArgumentException("the build has no position");
            buildAt = BlockPos.containing(at);
        }
        List<UltraWorldBosses.Spot> bosses = new ArrayList<>();
        if (json.has("bosses")) {
            for (JsonElement boss : json.getAsJsonArray("bosses")) bosses.add(boss(boss.getAsJsonObject()));
        }
        return new World(id, json, zone, List.copyOf(bosses), build, buildAt);
    }

    private static UltraWorldBosses.Spot boss(JsonObject json) {
        Vec3 at = position(json, "position");
        if (!json.has("boss") || at == null) throw new IllegalArgumentException("a boss needs boss and position");
        String name = json.get("boss").getAsString();
        return new UltraWorldBosses.Spot(ResourceLocation.parse(name.contains(":") ? name : Wormholes.MOD_ID + ":" + name), at,
                json.has("facing") ? Mth.wrapDegrees(json.get("facing").getAsFloat()) : 0);
    }

    private static Wall wall(JsonObject json) {
        Vec3 from = position(json, "from"), to = position(json, "to");
        if (from == null || to == null) throw new IllegalArgumentException("a wall needs from and to");
        return new Wall(from, to);
    }

    private static @Nullable Vec3 position(JsonObject json, String key) {
        JsonElement value = json.get(key);
        if (value == null) return null;
        if (!(value instanceof JsonArray list) || list.size() != 3) throw new IllegalArgumentException(key + " needs three numbers");
        return new Vec3(list.get(0).getAsDouble(), list.get(1).getAsDouble(), list.get(2).getAsDouble());
    }

    private static void prepare(MinecraftServer server) {
        for (World world : loaded.values()) {
            ServerLevel level = server.getLevel(world.dimension());
            if (level == null) {
                Wormholes.LOGGER.warn("Ultra Beast world {} has no dimension yet. New dimensions need a restart, not just /reload.",
                        world.id());
                continue;
            }
            if (world.build() == null) {
                placeFloor(level, world.zone().arrival());
                continue;
            }
            try {
                placeBuild(server, level, world);
            } catch (IOException | RuntimeException e) {
                Wormholes.LOGGER.error("Couldn't put the build {} in {}", world.build(), world.id(), e);
            }
        }
    }

    private static void placeFloor(ServerLevel level, BlockPos arrival) {
        level.getChunk(arrival);
        if (level.getHeight(Heightmap.Types.WORLD_SURFACE, arrival.getX(), arrival.getZ()) > level.getMinBuildHeight()) return;
        BlockPos from = arrival.offset(-FLOOR_REACH, -1, -FLOOR_REACH), to = arrival.offset(FLOOR_REACH, -1, FLOOR_REACH);
        for (BlockPos pos : BlockPos.betweenClosed(from, to)) {
            level.setBlock(pos, Blocks.SMOOTH_STONE.defaultBlockState(), PLACE_FLAGS);
        }
    }

    private static void placeBuild(MinecraftServer server, ServerLevel level, World world) throws IOException {
        Placed placed = Placed.of(level);
        long file = hash(server, world.build());
        if (placed.file == file) return;
        StructureTemplate template = server.getStructureManager().get(world.build())
                .orElseThrow(() -> new IOException("it isn't a structure file"));
        long began = System.nanoTime();
        Vec3i size = template.getSize();
        BlockPos at = world.buildAt();
        for (BlockPos pos : BlockPos.betweenClosed(at, at.offset(size.getX() - 1, size.getY() - 1, size.getZ() - 1))) {
            if (!level.getBlockState(pos).isAir()) level.setBlock(pos, Blocks.AIR.defaultBlockState(), PLACE_FLAGS);
        }
        StructurePlaceSettings settings = new StructurePlaceSettings().setKnownShape(true).setIgnoreEntities(placed.file != 0);
        template.placeInWorld(level, at, at, settings, level.getRandom(), PLACE_FLAGS);
        placed.set(file);
        Wormholes.LOGGER.info("Put the build {} ({} x {} x {}) in {} in {} ms",
                world.build(), size.getX(), size.getY(), size.getZ(), world.id(), (System.nanoTime() - began) / 1_000_000);
    }

    static void built(MinecraftServer server, ServerLevel level, ResourceLocation build) throws IOException {
        server.getStructureManager().remove(build);
        Placed.of(level).set(hash(server, build));
    }

    private static long hash(MinecraftServer server, ResourceLocation build) throws IOException {
        ResourceLocation file = build.withPath("structure/" + build.getPath() + ".nbt");
        Resource resource = server.getResourceManager().getResource(file).orElseThrow(() -> new IOException("there's no " + file));
        CRC32 crc = new CRC32();
        try (InputStream in = resource.open()) {
            crc.update(in.readAllBytes());
        }
        return crc.getValue() + 1;
    }

    private static final class Placed extends SavedData {
        private long file;

        static Placed of(ServerLevel level) {
            return level.getDataStorage().computeIfAbsent(new Factory<>(Placed::new, (tag, registries) -> {
                Placed placed = new Placed();
                placed.file = tag.getLong("file");
                return placed;
            }, null), Wormholes.MOD_ID + "_build");
        }

        void set(long file) {
            this.file = file;
            setDirty();
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
            tag.putLong("file", file);
            return tag;
        }
    }
}
