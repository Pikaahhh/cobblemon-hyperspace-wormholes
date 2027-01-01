package dev.hyperspacewormholes.wormholes.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import dev.hyperspacewormholes.Packets;
import dev.hyperspacewormholes.wormholes.*;
import dev.hyperspacewormholes.wormholes.client.cinematic.Cinematics;
import dev.hyperspacewormholes.wormholes.client.render.*;
import dev.hyperspacewormholes.wormholes.lodestone.Lodestones;
import dev.hyperspacewormholes.wormholes.network.*;
import dev.hyperspacewormholes.wormholes.ride.*;
import java.io.*;
import java.util.Map;
import java.util.function.*;
import net.minecraft.client.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.DimensionSpecialEffects.SkyType;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.common.NeoForge;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

public class WormholesClient {
    public static void init(IEventBus modBus) {
        Packets.onClient(GameplayConfig.Sync.TYPE, GameplayConfig::receive);
        Packets.onClient(UltraWorldsPayload.TYPE, payload -> {
            UltraWorlds.receive(payload.worlds());
            CustomWormholes.receive(payload.wormholes());
        });
        onDisconnect(() -> {
            GameplayConfig.forgetServer();
            UltraWorlds.receive(Map.of());
            CustomWormholes.receive(Map.of());
        });
        ModeScreen.register(modBus);
        modBus.addListener(EntityRenderersEvent.RegisterRenderers.class, event -> {
            event.registerEntityRenderer(Wormholes.WORMHOLE.get(), WormholeEntityRenderer::new);
            event.registerBlockEntityRenderer(Lodestones.BLOCK_ENTITY.get(), LodestoneLabelRenderer::new);
        });
        registerBlocks(modBus);
        modBus.addListener(RegisterDimensionSpecialEffectsEvent.class, WormholesClient::registerDimensions);
        registerRendering();
        registerRides();

        Packets.onClient(UltraBurstPayload.TYPE, UltraBurstScene::start);
        UltraBurstScene.register();
        Packets.onClient(BossTransitionPayload.TYPE, BossTransition::start);
        onTick(BossTransition::tick);
        WarpRenderTypes.register(modBus);
        BurnsSkyClient.register();
        BossClient.register();
        Packets.onClient(BossHudPayload.TYPE, BossHud::receive);
        Packets.onClient(BossAlliesPayload.TYPE, BossAlliesHud::receive);
        BossHud.register();
        BossAlliesHud.register();
        Cinematics.register();
        Packets.onClient(NecrozmaScenePayload.TYPE, Cinematics::receive);
        UltraWorldMusic.register();
        NecrozmaWeakened.register();
        UltraPlantAmbience.register();
        StatueMeshes.register();
        ForestLightShafts.register(modBus);
        ForestTrees.register();
        RoarClient.registerKeys(modBus);
        onTick(RoarClient::tick);
        onDisconnect(() -> {
            RideClient.reset();
            RiderArrivalClient.reset();
        });
    }

    private static void registerBlocks(IEventBus modBus) {
        modBus.addListener(RegisterColorHandlersEvent.Block.class, event -> {
            // No position when it's drawn outside of the world, like in a menu
            event.register((state, level, pos, tint) -> LuminescentIce.getColour(pos == null ? 64 : pos.getY()),
                    getIceBlocks());
            event.register((state, level, pos, tint) -> ForestBlocks.getLeafTint(pos, tint), ForestBlocks.BLOSSOM.get());
            event.register((state, level, pos, tint) -> ForestBlocks.getLitterTint(pos), ForestBlocks.LEAF_LITTER.get());
            event.register((state, level, pos, tint) -> getFoliageColour(level, pos), ForestBlocks.SKY_LEAVES.get());
        });
        modBus.addListener(RegisterColorHandlersEvent.Item.class,
                event -> event.register((stack, tint) -> LuminescentIce.getColour(70), LuminescentIce.ITEM.get()));
        modBus.addListener(FMLClientSetupEvent.class, event -> event.enqueueWork(() -> {
            for (Block block : getIceBlocks()) ItemBlockRenderTypes.setRenderLayer(block, RenderType.translucent());
            ItemBlockRenderTypes.setRenderLayer(ForestBlocks.BLOSSOM.get(), RenderType.cutout());
            ItemBlockRenderTypes.setRenderLayer(ForestBlocks.LEAF_LITTER.get(), RenderType.cutout());
            ItemBlockRenderTypes.setRenderLayer(ForestBlocks.SKY_LEAVES.get(), RenderType.cutoutMipped());
            ItemProperties.register(CosmicJar.ITEM.get(), Wormholes.id("energy"),
                    (stack, level, entity, seed) -> CosmicJar.getEnergy(stack) / (float) CosmicJar.CAPACITY);
        }));
        LuminescentIceModel.register(modBus);
    }

    private static Block[] getIceBlocks() {
        return LuminescentIce.getBlocks().toArray(Block[]::new);
    }

    private static int getFoliageColour(@Nullable BlockAndTintGetter level, @Nullable BlockPos pos) {
        if (level == null || pos == null) return FoliageColor.getDefaultColor();
        return BiomeColors.getAverageFoliageColor(level, pos);
    }

    private static void registerDimensions(RegisterDimensionSpecialEffectsEvent event) {
        Vec3 backdrop = new Vec3(0.02, 0.01, 0.06);
        BiFunction<Vec3, Float, Vec3> plain = (fog, brightness) -> fog;
        BiFunction<Vec3, Float, Vec3> overworld = (fog, brightness) ->
                fog.multiply(brightness * 0.94f + 0.06f, brightness * 0.94f + 0.06f, brightness * 0.91f + 0.09f);
        addEffects(event, "ultra_warp", Float.NaN, SkyType.NONE, true, false, (fog, brightness) -> backdrop,
                TunnelRenderer::renderSky);
        addEffects(event, "ultra_jungle", 260f, SkyType.NORMAL, false, true, overworld, null);
        addEffects(event, "ultra_ruin", Float.NaN, SkyType.NONE, false, true, plain, null);
        addEffects(event, "ultra_forest", Float.NaN, SkyType.NONE, false, true, plain, UltraForestSky::render);
        addEffects(event, "ultra_deep_sea", 192f, SkyType.NORMAL, false, false, overworld, null);
        addEffects(event, "ultra_wilds_cliff", 192f, SkyType.NORMAL, false, false, overworld, null);
        addEffects(event, "ultra_plant", 192f, SkyType.NORMAL, false, false, overworld, UltraPlantSky::render);
        addEffects(event, "ultra_desert", 192f, SkyType.NORMAL, false, false, overworld, null);
        addEffects(event, "ultra_megalopolis", 192f, SkyType.NORMAL, false, false, overworld, UltraMegalopolisSky::render);
    }

    private static void addEffects(RegisterDimensionSpecialEffectsEvent event, String name, float cloudHeight, SkyType type,
            boolean space, boolean clouds, BiFunction<Vec3, Float, Vec3> fogColour, @Nullable AfterShaders.Sky sky) {
        event.register(Wormholes.id(name), new DimensionSpecialEffects(cloudHeight, !space, type, space, false) {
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
                if (type == SkyType.NORMAL) return super.getSunriseColor(timeOfDay, partialTick);
                return null;
            }

            // These three return true to stop Minecraft drawing its own
            @Override
            public boolean renderSky(ClientLevel level, int ticks, float partialTick, Matrix4f view, Camera camera,
                                     Matrix4f projection, boolean foggy, Runnable setupFog) {
                if (sky == null) return false;
                setupFog.run();
                sky.draw(view, camera, partialTick);
                return true;
            }

            @Override
            public boolean renderClouds(ClientLevel level, int ticks, float partialTick, PoseStack pose, double camX, double camY,
                                        double camZ, Matrix4f view, Matrix4f projection) {
                return !clouds;
            }

            @Override
            public boolean renderSnowAndRain(ClientLevel level, int ticks, float partialTick, LightTexture light, double camX,
                                             double camY, double camZ) {
                return space;
            }
        });
    }

    private static void registerRendering() {
        RenderStages.start(event -> {
            WormholeEntityRenderer.clearQueued();
            ShadowThroughWater.keepDrawn();
        });
        RenderStages.beforeEntities(event -> ShadowThroughWater.saveTerrainDepth());
        RenderStages.afterEntities(event -> {
            TunnelRenderer.renderWorld(event);
            if (ShaderPacks.isInUse()) return;
            SkyClouds.render(event);
            LandingShadow.render(event);
        });
        RenderStages.beforeDebug(event -> WormholeEntityRenderer.saveSolidDepth());
        RenderStages.afterTranslucent(TunnelRenderer::renderAfterWater);
        RenderStages.last(WormholeEntityRenderer::drawLast);
        RenderStages.last(ShadowThroughWater::drawLast);
        // Shader packs need these to be drawn after them. The order matters
        AfterShaders.registerSky(Wormholes.ULTRA_PLANT, UltraPlantSky::render);
        AfterShaders.registerSky(Wormholes.ULTRA_FOREST, UltraForestSky::render);
        AfterShaders.registerSky(Wormholes.ULTRA_MEGALOPOLIS, UltraMegalopolisSky::renderFinished);
        AfterShaders.register(SkyClouds::render);
        AfterShaders.register(LandingShadow::render);
        AfterShaders.register(TunnelRenderer::renderFinished);
        AfterShaders.register(ShadowThroughWater::drawFinished);
        AfterShaders.register(WormholeEntityRenderer::drawFinished);
        onHud(RideHud::render);
    }

    private static void registerRides() {
        Packets.onClient(RideStartPayload.TYPE, RideClient::start);
        Packets.onClient(RideEndPayload.TYPE, payload -> RideClient.end());
        Packets.onClient(RideFollowPayload.TYPE, RideClient::onFollow);
        Packets.onClient(WarpFlashPayload.TYPE, payload -> RideClient.whiteOut(payload.ticks()));
        Packets.onClient(RideMusicPayload.TYPE, payload -> UltraWormholeMusic.start());
        Packets.onClient(RoarPayload.TYPE, payload -> RoarClient.startRoar(payload.entityId()));
        Packets.onClient(RiderEmergePayload.TYPE, RiderArrivalClient::start);
        onTick(RideClient::tick);
        onTick(RiderArrivalClient::tick);
    }

    // NeoForge calls this on the title screen too, before there's a player or a world
    public static void onDisconnect(Runnable task) {
        NeoForge.EVENT_BUS.addListener(ClientPlayerNetworkEvent.LoggingOut.class, event -> task.run());
    }

    public static void onTick(Consumer<Minecraft> task) {
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> task.accept(Minecraft.getInstance()));
    }

    public static void onHud(BiConsumer<GuiGraphics, DeltaTracker> draw) {
        NeoForge.EVENT_BUS.addListener(RenderGuiEvent.Post.class, event -> {
            RenderSystem.disableDepthTest();
            draw.accept(event.getGuiGraphics(), event.getPartialTick());
            RenderSystem.enableDepthTest();
        });
    }

    public static void registerShader(IEventBus modBus, String name, VertexFormat format, Consumer<ShaderInstance> loaded) {
        modBus.addListener(RegisterShadersEvent.class, event -> {
            try {
                event.registerShader(new ShaderInstance(event.getResourceProvider(), Wormholes.id(name), format), loaded);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });
    }
}
