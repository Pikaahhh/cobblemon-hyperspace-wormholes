package dev.hyperspacewormholes.wormholes;

import com.google.gson.*;
import com.mojang.serialization.*;
import dev.hyperspacewormholes.Packets;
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
import java.util.function.*;
import java.util.stream.IntStream;
import net.minecraft.advancements.CriterionTrigger;
import net.minecraft.commands.synchronization.*;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.level.*;
import net.minecraft.world.level.GameRules.*;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.placement.PlacementModifierType;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacementType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;
import net.neoforged.bus.api.*;
import net.neoforged.fml.ModContainer;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddPackFindersEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.player.*;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.server.*;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.registries.*;
import org.slf4j.*;

public class Wormholes {
    public static final String MOD_ID = "hyperspace_wormholes";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    private static final List<DeferredRegister<?>> REGISTERS = new ArrayList<>();
    private static final DeferredRegister<Feature<?>> FEATURES = createRegister(Registries.FEATURE);
    private static final DeferredRegister<MapCodec<? extends DensityFunction>> DENSITY_FUNCTIONS =
            createRegister(Registries.DENSITY_FUNCTION_TYPE);
    private static final DeferredRegister<PlacementModifierType<?>> PLACEMENT_MODIFIERS =
            createRegister(Registries.PLACEMENT_MODIFIER_TYPE);
    private static final DeferredRegister<StructureType<?>> STRUCTURES = createRegister(Registries.STRUCTURE_TYPE);
    private static final DeferredRegister<StructurePlacementType<?>> STRUCTURE_PLACEMENTS = createRegister(Registries.STRUCTURE_PLACEMENT);
    private static final DeferredRegister<StructurePieceType> STRUCTURE_PIECES = createRegister(Registries.STRUCTURE_PIECE);
    private static final DeferredRegister<StructureProcessorType<?>> PROCESSORS = createRegister(Registries.STRUCTURE_PROCESSOR);
    private static final DeferredRegister<SoundEvent> SOUNDS = createRegister(Registries.SOUND_EVENT);
    private static final DeferredRegister<EntityType<?>> ENTITIES = createRegister(Registries.ENTITY_TYPE);
    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = createRegister(NeoForgeRegistries.Keys.ATTACHMENT_TYPES);
    private static final DeferredRegister<ArgumentTypeInfo<?, ?>> ARGUMENTS = createRegister(Registries.COMMAND_ARGUMENT_TYPE);
    static final DeferredRegister<DataComponentType<?>> COMPONENTS = createRegister(Registries.DATA_COMPONENT_TYPE);
    static final DeferredRegister<CreativeModeTab> TABS = createRegister(Registries.CREATIVE_MODE_TAB);
    static final DeferredRegister<CriterionTrigger<?>> TRIGGERS = createRegister(Registries.TRIGGER_TYPE);
    static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(MOD_ID);
    static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MOD_ID);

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
        registerFeature("ultra_plant_towers", UltraPlantFeature::new);
        registerFeature("ultra_plant_canopy", UltraPlantCanopyFeature::new);
        registerFeature("ultra_desert_formations", UltraDesertFeature::new);
        registerFeature("ultra_desert_sands", UltraDesertSandFeature::new);
        registerFeature("ultra_crater_formations", UltraCraterFeature::new);
        registerFeature("scattered_zones", ScatteredZones::new);
        registerFeature("luminescent_ice", LuminescentIceFeature::new);
        registerFeature("wilds_290_rocks", () -> new ZoneRocksFeature("wilds_290",
                IntStream.rangeClosed(1, 20).mapToObj(i -> "wilds_290_rock" + i).toList()));
        registerFeature("jungle_286_trees", () -> new ZoneTreesFeature("jungle_286",
                List.of("jungle_286_tree1", "jungle_286_tree2", "jungle_286_tree3")));
        DENSITY_FUNCTIONS.register("zone_clearing", () -> ZoneClearing.CODEC);
        DENSITY_FUNCTIONS.register("zone_ground", () -> ZoneGround.CODEC);
        PLACEMENT_MODIFIERS.register("off_zone", () -> OffZoneFilter.TYPE);
        STRUCTURES.register("zone", () -> ZoneStructure.TYPE);
        STRUCTURE_PLACEMENTS.register("zone_spot", () -> ZoneSpotPlacement.TYPE);
        STRUCTURE_PIECES.register("zone_tile", () -> ZoneTilePiece.TYPE);
        PROCESSORS.register("zone_shading", () -> ZoneProcessors.SHADING);
        PROCESSORS.register("waterlog_in_water", () -> ZoneProcessors.WATERLOGGING);
        PROCESSORS.register("zone_carve", () -> ZoneProcessors.CARVING);
        for (String world : List.of("ultra_jungle", "ultra_deep_sea", "ultra_space_wilds", "ultra_crater", "ultra_desert",
                "ultra_plant", "ultra_megalopolis", "ultra_ruin", "ultra_forest")) {
            registerSound("music." + world);
        }
    }

    public static final Supplier<AttachmentType<HomePoint>> RETURN_POINT = registerAttachment("return_point", HomePoint.CODEC);
    // For all Ultra worlds, people have it saved as deep_sea_home
    public static final Supplier<AttachmentType<HomePoint>> ULTRA_HOME = registerAttachment("deep_sea_home", HomePoint.CODEC);
    public static final Supplier<AttachmentType<Long>> NEXT_RUN = registerAttachment("next_run", Codec.LONG);
    public static final Supplier<AttachmentType<Integer>> WHITE_WITHOUT_NECROZMA = registerAttachment("white_without_necrozma", Codec.INT);
    public static final Supplier<AttachmentType<Boolean>> NECROZMA_BEATEN = registerAttachment("necrozma_beaten", Codec.BOOL);
    public static final Supplier<AttachmentType<Boolean>> HOOPA_BEATEN = registerAttachment("hoopa_beaten", Codec.BOOL);
    public static final Supplier<AttachmentType<Integer>> SPLICES_WITHOUT_HOOPA = registerAttachment("splices_without_hoopa", Codec.INT);
    public static final Supplier<AttachmentType<Boolean>> PRISON_BOTTLE_TAKEN = registerAttachment("prison_bottle_taken", Codec.BOOL);
    public static final Supplier<AttachmentType<String>> HW_MODE = registerAttachment("hw_mode", Codec.STRING);
    public static final Supplier<AttachmentType<UUID>> OWN_PLAYER = registerAttachment("own_player", UUIDUtil.CODEC);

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
    public static final Key<BooleanValue> FORCE_PROGRESSION_MODE = GameRules.register("forceProgressionMode", Category.PLAYER,
            BooleanValue.create(false, (server, rule) -> HwModes.onForceChanged(server, rule.get())));
    public static final Key<BooleanValue> DISABLE_NATURAL_LEGENDARIES =
            registerBooleanRule("disableNaturalLegendaries", Category.SPAWNING, true);

    public static final DeferredHolder<EntityType<?>, EntityType<WormholeEntity>> WORMHOLE = ENTITIES.register("wormhole", () ->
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

    private static <T> DeferredRegister<T> createRegister(ResourceKey<Registry<T>> key) {
        DeferredRegister<T> register = DeferredRegister.create(key, MOD_ID);
        REGISTERS.add(register);
        return register;
    }

    private static void registerFeature(String path, Supplier<Feature<?>> feature) {
        FEATURES.register(path, feature);
    }

    private static SoundEvent registerSound(String path) {
        SoundEvent sound = SoundEvent.createVariableRangeEvent(id(path));
        SOUNDS.register(path, () -> sound);
        return sound;
    }

    public static <T> Supplier<AttachmentType<T>> registerAttachment(String path, Codec<T> codec) {
        return ATTACHMENTS.register(path, () -> AttachmentType.<T>builder(() -> null).serialize(codec).copyOnDeath().build());
    }

    private static Key<IntegerValue> registerIntRule(String name, Category category, int defaultValue, int min, int max) {
        return GameRules.register(name, category, IntegerValue.create(defaultValue, min, max, (server, rule) -> {}));
    }

    private static Key<BooleanValue> registerBooleanRule(String name, Category category, boolean defaultValue) {
        return GameRules.register(name, category, BooleanValue.create(defaultValue));
    }

    // Like Fabric's ENTITY_LOAD. Discarding the entity in there works too
    public static void onEntityLoad(BiConsumer<Entity, ServerLevel> handler) {
        NeoForge.EVENT_BUS.addListener((EntityJoinLevelEvent event) -> {
            if (!(event.getLevel() instanceof ServerLevel level)) return;
            handler.accept(event.getEntity(), level);
            if (event.getEntity().isRemoved()) event.setCanceled(true);
        });
    }

    public static void init(IEventBus modBus, ModContainer container) {
        REGISTERS.forEach(register -> register.register(modBus));
        BLOCKS.register(modBus);
        ITEMS.register(modBus);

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
        modBus.addListener(Wormholes::addPurplePack);

        UltraBeastSpawns.register();
        NaturalLegendaries.register();
        CosmicJar.register();
        LuminescentIce.register();
        UltraBarrier.register();
        MegaloLights.register();
        NaturalShapes.register();
        UltraSpaceTab.register();
        ItemAnalyser.register(modBus);
        SteamVent.register(modBus);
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
        Lodestones.register(modBus);

        registerEvents();
    }

    private static void addPurplePack(AddPackFindersEvent event) {
        event.addPackFinders(id("resourcepacks/purple_wormholes"), PackType.SERVER_DATA,
                Component.translatable("hyperspace_wormholes.pack.purple_wormholes"),
                PackSource.create(PackSource.NO_DECORATION, false), false, Pack.Position.TOP);
    }

    private static void registerPackets() {
        Packets.toClient(RideStartPayload.TYPE, RideStartPayload.CODEC);
        Packets.toClient(RideEndPayload.TYPE, RideEndPayload.CODEC);
        Packets.toClient(RideFollowPayload.TYPE, RideFollowPayload.CODEC);
        Packets.toClient(WarpFlashPayload.TYPE, WarpFlashPayload.CODEC);
        Packets.toClient(RoarPayload.TYPE, RoarPayload.CODEC);
        Packets.toClient(RideMusicPayload.TYPE, RideMusicPayload.CODEC);
        Packets.toClient(RiderEmergePayload.TYPE, RiderEmergePayload.CODEC);
        Packets.toServer(RiderEmergeDonePayload.TYPE, RiderEmergeDonePayload.CODEC, (payload, player) -> RiderArrival.onDone(player));
        Packets.toServer(RoarRequestPayload.TYPE, RoarRequestPayload.CODEC,
                (payload, player) -> LegendRoar.request(player, payload.waystones()));
        Packets.toServer(RideStatePayload.TYPE, RideStatePayload.CODEC, (payload, player) ->
                UltraWarpRide.handleRideState(player, payload));
        Packets.toClient(UltraBurstPayload.TYPE, UltraBurstPayload.CODEC);
        Packets.toClient(BossTransitionPayload.TYPE, BossTransitionPayload.CODEC);
        Packets.toClient(BossHudPayload.TYPE, BossHudPayload.CODEC);
        Packets.toClient(BossAlliesPayload.TYPE, BossAlliesPayload.CODEC);
        Packets.toClient(NecrozmaScenePayload.TYPE, NecrozmaScenePayload.CODEC);
        Packets.toClient(BurnsSkyPayload.TYPE, BurnsSkyPayload.CODEC);
        Packets.toClient(BurnsSkyStopPayload.TYPE, BurnsSkyStopPayload.CODEC);
    }

    private static void registerCommands() {
        ARGUMENTS.register("wormhole_order", () -> ArgumentTypeInfos.registerByClass(WormholeOrder.Argument.class,
                SingletonArgumentInfo.contextFree(WormholeOrder.Argument::new)));
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent event) -> {
            WormholeCommand.register(event.getDispatcher());
            UltraWorldCommand.register(event.getDispatcher());
        });
    }

    private static void registerEvents() {
        NeoForge.EVENT_BUS.addListener((PlayerInteractEvent.RightClickBlock event) -> {
            InteractionResult result = ItemAnalyser.onUseBlock(event.getEntity(), event.getLevel(), event.getHand(), event.getHitVec());
            if (result == InteractionResult.PASS) return;
            event.setCanceled(true);
            event.setCancellationResult(result);
        });
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> ItemAnalyser.tick(event.getServer()));
        NeoForge.EVENT_BUS.addListener((BlockEvent.BreakEvent event) -> {
            if (!ItemAnalyser.canBreak((Level) event.getLevel(), event.getPos())) event.setCanceled(true);
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (BlockEvent.BreakEvent event) ->
                ItemAnalyser.onBroken((Level) event.getLevel(), event.getPos(), event.getState()));

        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> UltraWarpRide.tick(event.getServer()));
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> LegendRoar.tick(event.getServer()));
        WormholeEntity.register();
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> WaysHome.tick(event.getServer()));
        PokemonArrivals.register();
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> RiderArrival.tick(event.getServer()));
        onEntityLoad((entity, level) -> StrayPokemon.onEntityLoad(entity));
        NeoForge.EVENT_BUS.addListener((ServerStoppingEvent event) -> {
            LegendRoar.onStopping();
            PokemonArrivals.finishAll();
            RiderArrival.finishAll();
        });
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> WaysHome.onStopped());
        onDisconnect((server, player) -> {
            UltraWarpRide.onDisconnect(player);
            WaysHome.onDisconnect(player);
            RiderArrival.onDone(player);
        });
    }

    public static void onDisconnect(BiConsumer<MinecraftServer, ServerPlayer> task) {
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> {
            ServerPlayer player = (ServerPlayer) event.getEntity();
            task.accept(player.server, player);
        });
    }
}
