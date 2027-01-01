package dev.hyperspacewormholes.wormholes.client;

import dev.hyperspacewormholes.wormholes.*;
import dev.hyperspacewormholes.wormholes.client.cinematic.Cinematics;
import dev.hyperspacewormholes.wormholes.client.render.*;
import dev.hyperspacewormholes.wormholes.lodestone.Lodestones;
import dev.hyperspacewormholes.wormholes.network.*;
import dev.hyperspacewormholes.wormholes.ride.*;
import java.util.*;
import java.util.function.*;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.*;
import net.fabricmc.fabric.api.client.rendering.v1.*;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.DimensionSpecialEffects.SkyType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

public class WormholesClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        onPacket(GameplayConfig.Sync.TYPE, GameplayConfig::receive);
        onPacket(UltraWorldsPayload.TYPE, payload -> {
            UltraWorlds.receive(payload.worlds());
            CustomWormholes.receive(payload.wormholes());
        });
        onDisconnect(() -> {
            GameplayConfig.forgetServer();
            UltraWorlds.receive(Map.of());
            CustomWormholes.receive(Map.of());
        });
        ModeScreen.register();
        EntityRendererRegistry.register(Wormholes.WORMHOLE, WormholeEntityRenderer::new);
        BlockEntityRenderers.register(Lodestones.BLOCK_ENTITY, LodestoneLabelRenderer::new);
        registerBlocks();
        registerDimensions();
        registerRendering();
        registerRides();

        onPacket(UltraBurstPayload.TYPE, UltraBurstScene::start);
        UltraBurstScene.register();
        onPacket(BossTransitionPayload.TYPE, BossTransition::start);
        ClientTickEvents.END_CLIENT_TICK.register(BossTransition::tick);
        WarpRenderTypes.register();
        BurnsSkyClient.register();
        BossClient.register();
        onPacket(BossHudPayload.TYPE, BossHud::receive);
        onPacket(BossAlliesPayload.TYPE, BossAlliesHud::receive);
        BossHud.register();
        BossAlliesHud.register();
        Cinematics.register();
        onPacket(NecrozmaScenePayload.TYPE, Cinematics::receive);
        UltraWorldMusic.register();
        NecrozmaWeakened.register();
        UltraPlantAmbience.register();
        StatueMeshes.register();
        ForestLightShafts.register();
        ForestTrees.register();
        RoarClient.registerKeys();
        ClientTickEvents.END_CLIENT_TICK.register(RoarClient::tick);
        onDisconnect(() -> {
            RideClient.reset();
            RiderArrivalClient.reset();
        });
    }

    private static void registerBlocks() {
        Block[] ice = LuminescentIce.getBlocks().toArray(Block[]::new);
        BlockRenderLayerMap.INSTANCE.putBlocks(RenderType.translucent(), ice);
        BlockRenderLayerMap.INSTANCE.putBlocks(RenderType.cutout(), ForestBlocks.BLOSSOM, ForestBlocks.LEAF_LITTER);
        BlockRenderLayerMap.INSTANCE.putBlocks(RenderType.cutoutMipped(), ForestBlocks.SKY_LEAVES);
        var colours = ColorProviderRegistry.BLOCK;
        // No position when it's drawn outside of the world, like in a menu
        colours.register((state, level, pos, tint) -> LuminescentIce.getColour(pos == null ? 64 : pos.getY()), ice);
        colours.register((state, level, pos, tint) -> ForestBlocks.getLeafTint(pos, tint), ForestBlocks.BLOSSOM);
        colours.register((state, level, pos, tint) -> ForestBlocks.getLitterTint(pos), ForestBlocks.LEAF_LITTER);
        colours.register((state, level, pos, tint) -> getFoliageColour(level, pos), ForestBlocks.SKY_LEAVES);
        ColorProviderRegistry.ITEM.register((stack, tint) -> LuminescentIce.getColour(70), LuminescentIce.ITEM);
        LuminescentIceModel.register();
        ItemProperties.register(CosmicJar.ITEM, Wormholes.id("energy"),
                (stack, level, entity, seed) -> CosmicJar.getEnergy(stack) / (float) CosmicJar.CAPACITY);
    }

    private static int getFoliageColour(@Nullable BlockAndTintGetter level, @Nullable BlockPos pos) {
        if (level == null || pos == null) return FoliageColor.getDefaultColor();
        return BiomeColors.getAverageFoliageColor(level, pos);
    }

    private static void registerDimensions() {
        Vec3 backdrop = new Vec3(0.02, 0.01, 0.06);
        addEffects("ultra_warp", Float.NaN, SkyType.NONE, true, (fog, brightness) -> backdrop);
        addEffects("ultra_jungle", 260f, SkyType.NORMAL, false, (fog, brightness) ->
                fog.multiply(brightness * 0.94f + 0.06f, brightness * 0.94f + 0.06f, brightness * 0.91f + 0.09f));
        addEffects("ultra_ruin", Float.NaN, SkyType.NONE, false, (fog, brightness) -> fog);
        addEffects("ultra_forest", Float.NaN, SkyType.NONE, false, (fog, brightness) -> fog);
        DimensionRenderingRegistry.registerSkyRenderer(Wormholes.ULTRA_WARP, TunnelRenderer::renderSky);
        DimensionRenderingRegistry.registerSkyRenderer(Wormholes.ULTRA_PLANT, UltraPlantSky::render);
        DimensionRenderingRegistry.registerSkyRenderer(Wormholes.ULTRA_FOREST, UltraForestSky::render);
        DimensionRenderingRegistry.registerSkyRenderer(Wormholes.ULTRA_MEGALOPOLIS, UltraMegalopolisSky::render);
        DimensionRenderingRegistry.registerWeatherRenderer(Wormholes.ULTRA_WARP, context -> {});
        List<ResourceKey<Level>> noClouds = List.of(Wormholes.ULTRA_WARP, Wormholes.ULTRA_DEEP_SEA, Wormholes.WILDS_CLIFF,
                Wormholes.ULTRA_PLANT, Wormholes.ULTRA_DESERT, Wormholes.ULTRA_MEGALOPOLIS);
        for (ResourceKey<Level> dimension : noClouds) {
            DimensionRenderingRegistry.registerCloudRenderer(dimension, context -> {});
        }
    }

    private static void addEffects(String name, float cloudHeight, SkyType sky, boolean space,
                                   BiFunction<Vec3, Float, Vec3> fogColour) {
        DimensionRenderingRegistry.registerDimensionEffects(Wormholes.id(name),
                new DimensionSpecialEffects(cloudHeight, !space, sky, space, false) {
            @Override
            public Vec3 getBrightnessDependentFogColor(Vec3 fog, float brightness) {
                return fogColour.apply(fog, brightness);
            }

            @Override
            public boolean isFoggyAt(int x, int y) {
                return false;
            }

            @Override
            public float[] getSunriseColor(float timeOfDay, float partialTick) {
                if (sky == SkyType.NORMAL) return super.getSunriseColor(timeOfDay, partialTick);
                return null;
            }
        });
    }

    private static void registerRendering() {
        WorldRenderEvents.START.register(context -> WormholeEntityRenderer.clearQueued());
        WorldRenderEvents.START.register(ShadowThroughWater::keepDrawn);
        WorldRenderEvents.BEFORE_ENTITIES.register(ShadowThroughWater::saveTerrainDepth);
        WorldRenderEvents.AFTER_ENTITIES.register(context -> {
            TunnelRenderer.renderWorld(context);
            if (ShaderPacks.isInUse()) return;
            SkyClouds.render(context);
            LandingShadow.render(context);
        });
        WorldRenderEvents.BEFORE_DEBUG_RENDER.register(WormholeEntityRenderer::saveSolidDepth);
        WorldRenderEvents.AFTER_TRANSLUCENT.register(TunnelRenderer::renderAfterWater);
        WorldRenderEvents.LAST.register(WormholeEntityRenderer::drawLast);
        WorldRenderEvents.LAST.register(ShadowThroughWater::drawLast);
        // Shader packs need these to be drawn after them. The order matters
        AfterShaders.registerSky(Wormholes.ULTRA_PLANT, UltraPlantSky::render);
        AfterShaders.registerSky(Wormholes.ULTRA_FOREST, UltraForestSky::render);
        AfterShaders.registerSky(Wormholes.ULTRA_MEGALOPOLIS, UltraMegalopolisSky::renderFinished);
        AfterShaders.register(SkyClouds::render);
        AfterShaders.register(LandingShadow::render);
        AfterShaders.register(TunnelRenderer::renderFinished);
        AfterShaders.register(ShadowThroughWater::drawFinished);
        AfterShaders.register(WormholeEntityRenderer::drawFinished);
        HudRenderCallback.EVENT.register(RideHud::render);
    }

    private static void registerRides() {
        onPacket(RideStartPayload.TYPE, RideClient::start);
        onPacket(RideEndPayload.TYPE, payload -> RideClient.end());
        onPacket(RideFollowPayload.TYPE, RideClient::onFollow);
        onPacket(WarpFlashPayload.TYPE, payload -> RideClient.whiteOut(payload.ticks()));
        onPacket(RideMusicPayload.TYPE, payload -> UltraWormholeMusic.start());
        onPacket(RoarPayload.TYPE, payload -> RoarClient.startRoar(payload.entityId()));
        onPacket(RiderEmergePayload.TYPE, RiderArrivalClient::start);
        ClientTickEvents.END_CLIENT_TICK.register(RideClient::tick);
        ClientTickEvents.END_CLIENT_TICK.register(RiderArrivalClient::tick);
    }

    private static <T extends CustomPacketPayload> void onPacket(CustomPacketPayload.Type<T> type, Consumer<T> handler) {
        ClientPlayNetworking.registerGlobalReceiver(type, (payload, context) -> handler.accept(payload));
    }

    // Fabric can call this from the network thread and the rest needs the game's
    public static void onDisconnect(Runnable task) {
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(task));
    }
}
