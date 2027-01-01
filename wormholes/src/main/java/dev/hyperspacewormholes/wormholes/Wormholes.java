package dev.hyperspacewormholes.wormholes;

import com.google.gson.*;
import com.mojang.serialization.Codec;
import dev.hyperspacewormholes.wormholes.boss.Bosses;
import dev.hyperspacewormholes.wormholes.entity.WormholeEntity;
import dev.hyperspacewormholes.wormholes.lodestone.Lodestones;
import dev.hyperspacewormholes.wormholes.modes.HwModes;
import dev.hyperspacewormholes.wormholes.network.*;
import dev.hyperspacewormholes.wormholes.ride.*;
import dev.hyperspacewormholes.wormholes.world.*;
import dev.hyperspacewormholes.wormholes.zmove.LightThatBurnsTheSky;
import java.io.*;
import java.util.*;
import java.util.function.BiConsumer;
import java.util.stream.IntStream;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.fabricmc.fabric.api.command.v2.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.fabricmc.fabric.api.event.player.*;
import net.fabricmc.fabric.api.gamerule.v1.*;
import net.fabricmc.fabric.api.networking.v1.*;
import net.fabricmc.fabric.api.resource.*;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.minecraft.commands.synchronization.SingletonArgumentInfo;
import net.minecraft.core.*;
import net.minecraft.core.registries.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.resources.*;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.GameRules.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.feature.Feature;
import org.slf4j.*;

public class Wormholes implements ModInitializer {
    public static final String MOD_ID = "hyperspace_wormholes";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    public static final ResourceKey<Level> ULTRA_WARP = createDimensionKey("ultra_warp");
    public static final ResourceKey<Level> ULTRA_DEEP_SEA = createDimensionKey("ultra_deep_sea");
    public static final ResourceKey<Level> ULTRA_JUNGLE = createDimensionKey("ultra_jungle");
    public static final ResourceKey<Level> ULTRA_PLANT = createDimensionKey("ultra_plant");
    public static final ResourceKey<Level> ULTRA_DESERT = createDimensionKey("ultra_desert");
    public static final ResourceKey<Level> ULTRA_CRATER = createDimensionKey("ultra_crater");
    public static final ResourceKey<Level> ULTRA_MEGALOPOLIS = createDimensionKey("ultra_megalopolis");
    public static final ResourceKey<Level> ULTRA_RUIN = createDimensionKey("ultra_ruin");
    public static final ResourceKey<Level> ULTRA_FOREST = createDimensionKey("ultra_forest");
    public static final ResourceKey<Level> WILDS_CLIFF = createDimensionKey("ultra_wilds_cliff");
    public static final ResourceKey<Level> WILDS_CRAG = createDimensionKey("ultra_wilds_crag");
    public static final ResourceKey<Level> WILDS_CAVE = createDimensionKey("ultra_wilds_cave");
    public static final ResourceKey<Level> WILDS_WATER = createDimensionKey("ultra_wilds_water");

    static {
        registerFeature("ultra_plant_towers", new UltraPlantFeature());
        registerFeature("ultra_plant_canopy", new UltraPlantCanopyFeature());
        registerFeature("ultra_desert_formations", new UltraDesertFeature());
        registerFeature("ultra_desert_sands", new UltraDesertSandFeature());
        registerFeature("ultra_crater_formations", new UltraCraterFeature());
        registerFeature("scattered_zones", new ScatteredZones());
        registerFeature("luminescent_ice", new LuminescentIceFeature());
        registerFeature("wilds_290_rocks", new ZoneRocksFeature("wilds_290",
                IntStream.rangeClosed(1, 20).mapToObj(i -> "wilds_290_rock" + i).toList()));
        registerFeature("jungle_286_trees", new ZoneTreesFeature("jungle_286",
                List.of("jungle_286_tree1", "jungle_286_tree2", "jungle_286_tree3")));
        Registry.register(BuiltInRegistries.DENSITY_FUNCTION_TYPE, id("zone_clearing"), ZoneClearing.CODEC);
        Registry.register(BuiltInRegistries.DENSITY_FUNCTION_TYPE, id("zone_ground"), ZoneGround.CODEC);
        Registry.register(BuiltInRegistries.PLACEMENT_MODIFIER_TYPE, id("off_zone"), OffZoneFilter.TYPE);
        Registry.register(BuiltInRegistries.STRUCTURE_TYPE, id("zone"), ZoneStructure.TYPE);
        Registry.register(BuiltInRegistries.STRUCTURE_PLACEMENT, id("zone_spot"), ZoneSpotPlacement.TYPE);
        Registry.register(BuiltInRegistries.STRUCTURE_PIECE, id("zone_tile"), ZoneTilePiece.TYPE);
        Registry.register(BuiltInRegistries.STRUCTURE_PROCESSOR, id("zone_shading"), ZoneProcessors.SHADING);
        Registry.register(BuiltInRegistries.STRUCTURE_PROCESSOR, id("waterlog_in_water"), ZoneProcessors.WATERLOGGING);
        Registry.register(BuiltInRegistries.STRUCTURE_PROCESSOR, id("zone_carve"), ZoneProcessors.CARVING);
        for (String world : List.of("ultra_jungle", "ultra_deep_sea", "ultra_space_wilds", "ultra_crater", "ultra_desert",
                "ultra_plant", "ultra_megalopolis", "ultra_ruin", "ultra_forest")) {
            registerSound("music." + world);
        }
    }

    public static final AttachmentType<HomePoint> RETURN_POINT = registerAttachment("return_point", HomePoint.CODEC);
    // For all Ultra worlds, people have it saved as deep_sea_home
    public static final AttachmentType<HomePoint> ULTRA_HOME = registerAttachment("deep_sea_home", HomePoint.CODEC);
    public static final AttachmentType<Long> NEXT_RUN = registerAttachment("next_run", Codec.LONG);
    public static final AttachmentType<Integer> WHITE_WITHOUT_NECROZMA = registerAttachment("white_without_necrozma", Codec.INT);
    public static final AttachmentType<Boolean> NECROZMA_BEATEN = registerAttachment("necrozma_beaten", Codec.BOOL);
    public static final AttachmentType<Boolean> HOOPA_BEATEN = registerAttachment("hoopa_beaten", Codec.BOOL);
    public static final AttachmentType<Integer> SPLICES_WITHOUT_HOOPA = registerAttachment("splices_without_hoopa", Codec.INT);
    public static final AttachmentType<Boolean> PRISON_BOTTLE_TAKEN = registerAttachment("prison_bottle_taken", Codec.BOOL);
    public static final AttachmentType<String> HW_MODE = registerAttachment("hw_mode", Codec.STRING);
    public static final AttachmentType<UUID> OWN_PLAYER = registerAttachment("own_player", UUIDUtil.CODEC);

    public static final Key<IntegerValue> WORMHOLE_COOLDOWN =
            registerIntRule("wormholeCooldown", Category.PLAYER, 150, 0, Integer.MAX_VALUE);
    public static final Key<IntegerValue> MAX_DISTORTIONS_PER_PLAYER =
            registerIntRule("maxDistortionsPerPlayer", Category.SPAWNING, 2, 0, 16);
    public static final Key<IntegerValue> DISTORTION_LIFE_TIME = registerIntRule("distortionLifeTime", Category.SPAWNING, 60, 1, 10080);
    public static final Key<BooleanValue> DISTORTION_AVOID_BASES = registerBooleanRule("distortionAvoidBases", Category.SPAWNING, false);
    public static final Key<IntegerValue> DISTORTION_BASE_DISTANCE =
            registerIntRule("distortionBaseDistance", Category.SPAWNING, 128, 0, 1000);
    public static final Key<BooleanValue> ENABLE_HARD_BOSS_MODE = registerBooleanRule("enableHardBossMode", Category.MOBS, false);
    public static final Key<BooleanValue> ENABLE_LEGENDARY_HYPERSPACE =
            registerBooleanRule("enableLegendaryHyperspace", Category.SPAWNING, true);
    public static final Key<BooleanValue> ENABLE_LEGENDARY_WORMHOLE =
            registerBooleanRule("enableLegendaryWormhole", Category.SPAWNING, true);
    public static final Key<BooleanValue> ENABLE_LEGENDARY_ALPHA = registerBooleanRule("enableLegendaryAlpha", Category.SPAWNING, true);
    public static final Key<BooleanValue> MOVE_BREAKS_MONITOR = registerBooleanRule("moveBreaksMonitor", Category.MOBS, true);
    public static final Key<BooleanValue> FORCE_PROGRESSION_MODE = GameRuleRegistry.register("forceProgressionMode", Category.PLAYER,
            GameRuleFactory.createBooleanRule(false, (server, rule) -> HwModes.onForceChanged(server, rule.get())));
    public static final Key<BooleanValue> DISABLE_NATURAL_LEGENDARIES =
            registerBooleanRule("disableNaturalLegendaries", Category.SPAWNING, true);

    public static final EntityType<WormholeEntity> WORMHOLE = Registry.register(BuiltInRegistries.ENTITY_TYPE, id("wormhole"),
            EntityType.Builder.<WormholeEntity>of(WormholeEntity::new, MobCategory.MISC).sized(WormholeEntity.SIZE, WormholeEntity.SIZE)
                    .clientTrackingRange(32).updateInterval(20).fireImmune().build(MOD_ID + ":wormhole"));
    public static final SoundEvent ULTRA_WORMHOLE_MUSIC = registerSound("music_disc.ultra_wormhole");

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }

    private static ResourceKey<Level> createDimensionKey(String path) {
        return ResourceKey.create(Registries.DIMENSION, id(path));
    }

    public static void readFiles(ResourceManager manager, FileToIdConverter files, String error,
                                 BiConsumer<ResourceLocation, JsonObject> consumer) {
        files.listMatchingResources(manager).forEach((file, resource) -> {
            try (Reader reader = resource.openAsReader()) {
                consumer.accept(files.fileToId(file), JsonParser.parseReader(reader).getAsJsonObject());
            } catch (IOException | RuntimeException e) {
                LOGGER.error(error, file, e);
            }
        });
    }

    private static void registerFeature(String path, Feature<?> feature) {
        Registry.register(BuiltInRegistries.FEATURE, id(path), feature);
    }

    private static SoundEvent registerSound(String path) {
        return Registry.register(BuiltInRegistries.SOUND_EVENT, id(path), SoundEvent.createVariableRangeEvent(id(path)));
    }

    private static Key<IntegerValue> registerIntRule(String name, Category category, int defaultValue, int min, int max) {
        return GameRuleRegistry.register(name, category, GameRuleFactory.createIntRule(defaultValue, min, max));
    }

    private static Key<BooleanValue> registerBooleanRule(String name, Category category, boolean defaultValue) {
        return GameRuleRegistry.register(name, category, GameRuleFactory.createBooleanRule(defaultValue));
    }

    private static <T> AttachmentType<T> registerAttachment(String path, Codec<T> codec) {
        return AttachmentRegistry.create(id(path), builder -> builder.persistent(codec).copyOnDeath());
    }

    @Override
    public void onInitialize() {
        WormholeConfig.load();
        GameplayConfig.register();
        HwModes.register();
        PokemonTags.register();
        WormholePools.register();
        UltraBeasts.register();
        DesertBlocks.register();
        ForestBlocks.register();

        registerPackets();
        registerCommands();
        registerPurplePack();

        UltraBeastSpawns.register();
        NaturalLegendaries.register();
        CosmicJar.register();
        LuminescentIce.register();
        UltraBarrier.register();
        MegaloLights.register();
        NaturalShapes.register();
        UltraSpaceTab.register();
        ItemAnalyser.register();
        SteamVent.register();
        DuplicatePokemonCleanup.register();
        Mounts.register();
        UltraDeepSea.register();
        UltraBeastWorlds.register();
        UltraWorlds.register();
        UltraDimensions.register();
        UltraNoBuilding.register();
        UltraZones.register();
        MegaloKeepOut.register();
        OwnEncounters.register();
        WildsShadows.register();
        ZoneLeaps.register();
        CraterGiants.register();
        RuinGuzzlord.register();
        PlantXurkitrees.register();
        NecrozmaFight.register();
        Bosses.register();
        LightThatBurnsTheSky.register();
        UltraStays.register();
        UltraPlantLightning.register();
        WormholesAdvancements.register();
        Lodestones.register();

        registerEvents();
    }

    private static void registerPackets() {
        PayloadTypeRegistry.playS2C().register(RideStartPayload.TYPE, RideStartPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(RideEndPayload.TYPE, RideEndPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(RideFollowPayload.TYPE, RideFollowPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(WarpFlashPayload.TYPE, WarpFlashPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(RoarPayload.TYPE, RoarPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(RideMusicPayload.TYPE, RideMusicPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(RiderEmergePayload.TYPE, RiderEmergePayload.CODEC);
        PayloadTypeRegistry.playC2S().register(RiderEmergeDonePayload.TYPE, RiderEmergeDonePayload.CODEC);
        PayloadTypeRegistry.playC2S().register(RoarRequestPayload.TYPE, RoarRequestPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(RideStatePayload.TYPE, RideStatePayload.CODEC);
        PayloadTypeRegistry.playS2C().register(UltraBurstPayload.TYPE, UltraBurstPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(BossTransitionPayload.TYPE, BossTransitionPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(BossHudPayload.TYPE, BossHudPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(BossAlliesPayload.TYPE, BossAlliesPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(NecrozmaScenePayload.TYPE, NecrozmaScenePayload.CODEC);
        PayloadTypeRegistry.playS2C().register(BurnsSkyPayload.TYPE, BurnsSkyPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(BurnsSkyStopPayload.TYPE, BurnsSkyStopPayload.CODEC);

        ServerPlayNetworking.registerGlobalReceiver(RideStatePayload.TYPE,
                (payload, context) -> UltraWarpRide.handleRideState(context.player(), payload));
        ServerPlayNetworking.registerGlobalReceiver(RoarRequestPayload.TYPE,
                (payload, context) -> LegendRoar.request(context.player(), payload.waystones()));
        ServerPlayNetworking.registerGlobalReceiver(RiderEmergeDonePayload.TYPE,
                (payload, context) -> RiderArrival.onDone(context.player()));
    }

    private static void registerCommands() {
        ArgumentTypeRegistry.registerArgumentType(id("wormhole_order"), WormholeOrder.Argument.class,
                SingletonArgumentInfo.contextFree(WormholeOrder.Argument::new));
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
            WormholeCommand.register(dispatcher);
            UltraWorldCommand.register(dispatcher);
        });
    }

    private static void registerPurplePack() {
        ModContainer mod = FabricLoader.getInstance().getModContainer(MOD_ID).orElseThrow();
        ResourceManagerHelper.registerBuiltinResourcePack(id("purple_wormholes"), mod,
                Component.translatable("hyperspace_wormholes.pack.purple_wormholes"), ResourcePackActivationType.NORMAL);
    }

    private static void registerEvents() {
        UseBlockCallback.EVENT.register(ItemAnalyser::onUseBlock);
        ServerTickEvents.END_SERVER_TICK.register(ItemAnalyser::tick);
        PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, blockEntity) -> ItemAnalyser.canBreak(level, pos));
        PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, blockEntity) -> ItemAnalyser.onBroken(level, pos, state));

        ServerTickEvents.END_SERVER_TICK.register(UltraWarpRide::tick);
        ServerTickEvents.END_SERVER_TICK.register(LegendRoar::tick);
        WormholeEntity.register();
        ServerTickEvents.END_SERVER_TICK.register(WaysHome::tick);
        PokemonArrivals.register();
        ServerTickEvents.END_SERVER_TICK.register(RiderArrival::tick);
        ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> StrayPokemon.onEntityLoad(entity));
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            LegendRoar.onStopping();
            PokemonArrivals.finishAll();
            RiderArrival.finishAll();
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> WaysHome.onStopped());
        onDisconnect((server, player) -> {
            UltraWarpRide.onDisconnect(player);
            WaysHome.onDisconnect(player);
            RiderArrival.onDone(player);
        });
    }

    // Fabric can call this from the network thread
    public static void onDisconnect(BiConsumer<MinecraftServer, ServerPlayer> task) {
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            if (server.isSameThread()) task.accept(server, handler.player);
            else server.execute(() -> task.accept(server, handler.player));
        });
    }
}
