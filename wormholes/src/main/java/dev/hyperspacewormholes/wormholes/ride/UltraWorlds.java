package dev.hyperspacewormholes.wormholes.ride;

import com.google.common.base.Suppliers;
import com.google.gson.*;
import dev.hyperspacewormholes.Packets;
import dev.hyperspacewormholes.wormholes.Wormholes;
import dev.hyperspacewormholes.wormholes.network.UltraWorldsPayload;
import dev.hyperspacewormholes.wormholes.world.*;
import java.io.*;
import java.util.*;
import java.util.function.Supplier;
import java.util.stream.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.game.ClientboundGameEventPacket;
import net.minecraft.resources.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.util.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.*;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

public final class UltraWorlds {
    static final FileToIdConverter FILES = FileToIdConverter.json("hyperspace_wormholes/ultra_worlds");
    static final int DAY_LENGTH = 24000;
    private static final int WORMHOLE_DISTANCE = 12;
    private static final int NO_SET_TIME = -1;
    private static volatile Map<ResourceKey<Level>, World> customWorlds = Map.of();
    private static volatile Map<ResourceKey<Level>, World> changedBuiltIns = Map.of();
    private static final Set<ResourceKey<Level>> brokenFiles = new HashSet<>();

    record World(ResourceLocation id, JsonObject json, Supplier<Zone> zoneSupplier, List<UltraWorldBosses.BossSpot> bosses,
                 @Nullable Build build, boolean spawning, boolean weather, boolean building,
                 boolean reset, int time, @Nullable Float beastFacing) {
        Zone zone() {
            return zoneSupplier.get();
        }

        ResourceKey<Level> dimension() {
            return ResourceKey.create(Registries.DIMENSION, id);
        }
    }

    record Build(ResourceLocation structure, BlockPos pos) {}

    public static void register() {
        Packets.toClient(UltraWorldsPayload.TYPE, UltraWorldsPayload.CODEC);
        NeoForge.EVENT_BUS.addListener((ServerAboutToStartEvent event) -> loadWorlds(event.getServer()));
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent event) -> prepareWorlds(event.getServer()));
        NeoForge.EVENT_BUS.addListener((OnDatapackSyncEvent event) -> {
            if (event.getPlayer() != null) return;
            MinecraftServer server = event.getPlayerList().getServer();
            loadWorlds(server);
            prepareWorlds(server);
            sendToPlayers(server);
        });
        UltraWorldSpawns.register();
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> {
            WallPreview.tick(event.getServer());
            UltraWorldBosses.tick(event.getServer());
        });
        Wormholes.onEntityLoad(UltraWorldBosses::onLoad);
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> {
            setWorlds(Map.of());
            UltraWorldBosses.clear();
            WallPreview.clear();
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent event) ->
                PacketDistributor.sendToPlayer((ServerPlayer) event.getEntity(), getPayload()));
    }

    public static List<ResourceKey<Level>> getDimensions() {
        return List.copyOf(customWorlds.keySet());
    }

    public static boolean has(ResourceKey<Level> dimension) {
        return customWorlds.containsKey(dimension);
    }

    static @Nullable World get(ResourceKey<Level> dimension) {
        return customWorlds.get(dimension);
    }

    public static @Nullable Zone getZone(ResourceKey<Level> dimension) {
        return getZone(customWorlds.get(dimension));
    }

    static @Nullable Zone getChangedZone(ResourceKey<Level> dimension) {
        return getZone(changedBuiltIns.get(dimension));
    }

    private static @Nullable Zone getZone(@Nullable World world) {
        if (world == null) return null;
        return world.zone();
    }

    public static long getTime(Level level, long normalTime) {
        World world = customWorlds.get(level.dimension());
        if (world == null || world.time() == NO_SET_TIME) return normalTime;
        return world.time();
    }

    public static boolean hasWeather(Level level) {
        World world = customWorlds.get(level.dimension());
        return world == null || world.weather();
    }

    static boolean allowsBuilding(Level level) {
        World world = customWorlds.getOrDefault(level.dimension(), changedBuiltIns.get(level.dimension()));
        return world != null && world.building();
    }

    // Someone might have built in a world before breaking its file, so those are kept too
    static List<ResourceKey<Level>> getKeptBuiltIns() {
        return Stream.concat(brokenFiles.stream(), changedBuiltIns.values().stream().filter(world -> !world.reset()).map(World::dimension))
                .filter(UltraZones::isBuiltIn).toList();
    }

    static List<ResourceKey<Level>> getResettingCustomWorlds(MinecraftServer server) {
        List<ResourceKey<Level>> worlds = new ArrayList<>();
        for (World world : customWorlds.values()) {
            if (!world.reset()) continue;
            if (UltraWorldBuilds.isSaved(server, world.build())) worlds.add(world.dimension());
            else Wormholes.LOGGER.warn("Not resetting {}, as there's no saved build to put back", world.id());
        }
        return worlds;
    }

    static float getBeastFacing(Level level, float normalFacing) {
        World world = customWorlds.get(level.dimension());
        if (world == null || world.beastFacing() == null) return normalFacing;
        return world.beastFacing();
    }

    static boolean hasWalls(Level level) {
        Zone zone = getZone(level.dimension());
        return zone != null && !zone.walls().isEmpty() && !zone.closed();
    }

    public static void receive(Map<ResourceLocation, String> files) {
        Map<ResourceKey<Level>, World> worlds = new HashMap<>();
        files.forEach((id, json) -> {
            World world = parse(id, JsonParser.parseString(json).getAsJsonObject());
            worlds.put(world.dimension(), world);
        });
        setWorlds(worlds);
    }

    private static void setWorlds(Map<ResourceKey<Level>, World> worlds) {
        Map<ResourceKey<Level>, World> builtIn = new HashMap<>();
        Map<ResourceKey<Level>, World> custom = new HashMap<>();
        worlds.forEach((dimension, world) -> {
            if (UltraZones.isBuiltIn(dimension)) builtIn.put(dimension, world);
            else custom.put(dimension, world);
        });
        changedBuiltIns = Map.copyOf(builtIn);
        customWorlds = Map.copyOf(custom);
    }

    static void changeWorld(MinecraftServer server, World world) {
        Map<ResourceKey<Level>, World> worlds = new HashMap<>(customWorlds);
        worlds.put(world.dimension(), world);
        customWorlds = Map.copyOf(worlds);
        sendToPlayers(server);
    }

    private static void sendToPlayers(MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            PacketDistributor.sendToPlayer(player, getPayload());
            sendWeather(player);
        }
    }

    // Players who arrived while weather was off never heard about the rain
    private static void sendWeather(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        player.connection.send(new ClientboundGameEventPacket(ClientboundGameEventPacket.RAIN_LEVEL_CHANGE, level.getRainLevel(1)));
        player.connection.send(new ClientboundGameEventPacket(ClientboundGameEventPacket.THUNDER_LEVEL_CHANGE, level.getThunderLevel(1)));
    }

    private static UltraWorldsPayload getPayload() {
        return new UltraWorldsPayload(Stream.of(customWorlds, changedBuiltIns).flatMap(worlds -> worlds.values().stream())
                .collect(Collectors.toMap(World::id, world -> world.json().toString())), CustomWormholes.getFiles());
    }

    private static void loadWorlds(MinecraftServer server) {
        ScatteredZones.load(server);
        brokenFiles.clear();
        Map<ResourceKey<Level>, World> worlds = new HashMap<>();
        new TreeMap<>(FILES.listMatchingResources(server.getResourceManager())).forEach((file, resource) -> {
            try (Reader reader = resource.openAsReader()) {
                World world = parse(FILES.fileToId(file), JsonParser.parseReader(reader).getAsJsonObject());
                worlds.put(world.dimension(), world);
                if (!world.bosses().isEmpty() && UltraZones.isBuiltIn(world.dimension())) {
                    Wormholes.LOGGER.warn("The bosses in {} won't be used, as they only work in custom worlds", file);
                }
            } catch (IOException | RuntimeException e) {
                brokenFiles.add(ResourceKey.create(Registries.DIMENSION, FILES.fileToId(file)));
                Wormholes.LOGGER.error("Skipping Ultra Beast world file {} from {}: {}", file, resource.sourcePackId(), e.getMessage());
            }
        });
        setWorlds(worlds);
        UltraWorldBosses.retryFailed();
        if (customWorlds.isEmpty()) return;
        Wormholes.LOGGER.info("Loaded Ultra Beast worlds from datapacks: {}",
                customWorlds.keySet().stream().map(ResourceKey::location).toList());
    }

    static World parse(ResourceLocation id, JsonObject json) {
        ResourceKey<Level> dimension = ResourceKey.create(Registries.DIMENSION, id);
        boolean builtIn = UltraZones.isBuiltIn(dimension);
        if (!builtIn && (id.getNamespace().equals(ResourceLocation.DEFAULT_NAMESPACE) || id.getNamespace().equals(Wormholes.MOD_ID))) {
            throw new IllegalArgumentException("there's no Ultra Beast world called " + id);
        }
        Vec3 arrival = getPosition(json, "arrival");
        if (arrival == null) throw new IllegalArgumentException("no arrival");
        float facing = getFacing(json, "facing", 0);
        Vec3 beast = getPosition(json, "ultra_beast");

        Vec3 behind = arrival.subtract(Vec3.directionFromRotation(0, facing).scale(WORMHOLE_DISTANCE));
        Vec3 wormhole = json.has("wormhole") ? getPosition(json, "wormhole") : behind;
        float towards = getFacing(json, "wormhole_facing", WildsShadows.getYawTo(wormhole, arrival));
        List<Wall> walls = new ArrayList<>();
        for (JsonElement wall : getList(json, "walls")) walls.add(parseWall(wall.getAsJsonObject()));
        float radius = WormholeExits.EXIT_RADIUS;
        Zone.Exit exit = new Zone.Exit(wormhole.add(0, radius, 0), towards, RiderArrival.EXIT_PITCH, radius);
        Supplier<Zone> zone;
        if (builtIn) {
            zone = Suppliers.memoize(() ->
                    UltraZones.getBuiltIn(dimension).withLayout(arrival, facing, beast, wormhole, towards, walls));
        } else {
            zone = Suppliers.ofInstance(Zone.createCustom(arrival, facing, beast, exit, walls));
        }

        Build build = null;
        if (json.has("build")) build = parseBuild(json.getAsJsonObject("build"));
        List<UltraWorldBosses.BossSpot> bosses = new ArrayList<>();
        for (JsonElement boss : getList(json, "bosses")) bosses.add(parseBoss(boss.getAsJsonObject()));
        boolean spawning = GsonHelper.getAsBoolean(json, "spawning", false);
        boolean weather = GsonHelper.getAsBoolean(json, "weather", false);
        boolean building = GsonHelper.getAsBoolean(json, "building", false);
        boolean reset = GsonHelper.getAsBoolean(json, "reset", builtIn);
        int time = GsonHelper.getAsInt(json, "time", NO_SET_TIME);
        if (time < NO_SET_TIME || time >= DAY_LENGTH) throw new IllegalArgumentException("time needs to be from 0 to 23999");
        Float beastFacing = null;
        if (json.has("ultra_beast_facing")) beastFacing = getFacing(json, "ultra_beast_facing", 0);
        return new World(id, json, zone, List.copyOf(bosses), build, spawning, weather, building, reset, time, beastFacing);
    }

    private static Build parseBuild(JsonObject json) {
        ResourceLocation structure = ResourceLocation.parse(json.get("structure").getAsString());
        Vec3 pos = getPosition(json, "position");
        if (pos == null) throw new IllegalArgumentException("the build has no position");
        return new Build(structure, BlockPos.containing(pos));
    }

    private static JsonArray getList(JsonObject json, String key) {
        if (json.has(key)) return json.getAsJsonArray(key);
        return new JsonArray();
    }

    private static float getFacing(JsonObject json, String key, float fallback) {
        if (json.has(key)) return Mth.wrapDegrees(json.get(key).getAsFloat());
        return fallback;
    }

    private static UltraWorldBosses.BossSpot parseBoss(JsonObject json) {
        Vec3 pos = getPosition(json, "position");
        if (!json.has("boss") || pos == null) throw new IllegalArgumentException("a boss needs boss and position");
        String name = json.get("boss").getAsString();
        if (!name.contains(":")) name = Wormholes.MOD_ID + ":" + name;
        return new UltraWorldBosses.BossSpot(ResourceLocation.parse(name), pos, getFacing(json, "facing", 0));
    }

    private static Wall parseWall(JsonObject json) {
        Vec3 from = getPosition(json, "from"), to = getPosition(json, "to");
        if (from == null || to == null) throw new IllegalArgumentException("a wall needs from and to");
        return new Wall(from, to);
    }

    private static @Nullable Vec3 getPosition(JsonObject json, String key) {
        JsonElement value = json.get(key);
        if (value == null) return null;
        if (!(value instanceof JsonArray list) || list.size() != 3) {
            throw new IllegalArgumentException(key + " needs three numbers");
        }
        return new Vec3(list.get(0).getAsDouble(), list.get(1).getAsDouble(), list.get(2).getAsDouble());
    }

    private static void prepareWorlds(MinecraftServer server) {
        CustomWormholes.load(server);
        for (World world : customWorlds.values()) {
            ServerLevel level = server.getLevel(world.dimension());
            if (level == null) {
                Wormholes.LOGGER.warn("Ultra Beast world {} has no dimension yet. New dimensions need a restart, not just /reload.",
                        world.id());
                continue;
            }
            if (world.build() == null) {
                UltraWorldBuilds.placeFloor(level, world.zone().arrival());
                continue;
            }
            try {
                UltraWorldBuilds.place(level, world.id(), world.build());
            } catch (IOException | RuntimeException e) {
                Wormholes.LOGGER.error("Couldn't put the build {} in {}", world.build().structure(), world.id(), e);
            }
        }
    }
}
