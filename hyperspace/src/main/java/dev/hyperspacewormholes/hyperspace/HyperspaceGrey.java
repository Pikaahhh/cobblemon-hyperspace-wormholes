package dev.hyperspacewormholes.hyperspace;

import com.mojang.blaze3d.pipeline.*;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.hyperspacewormholes.hyperspace.mixin.PostChainAccessor;
import dev.hyperspacewormholes.wormholes.client.render.*;
import java.util.stream.Stream;
import net.minecraft.client.*;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.item.*;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.*;
import org.joml.Matrix4fStack;

public class HyperspaceGrey {
    private static PostChain chain;
    private static int width;
    private static int height;
    private static boolean drawingColour;
    private static boolean failed;

    public static void register(IEventBus modBus) {
        RenderStages.last(HyperspaceGrey::render);
        modBus.addListener((RegisterClientReloadListenersEvent event) ->
                event.registerReloadListener((ResourceManagerReloadListener) manager -> {
                    if (chain != null) chain.close();
                    chain = null;
                    failed = false;
                    width = -1;
                }));
    }

    private static void render(RenderLevelStageEvent event) {
        HyperspaceEdge.prepare(event);
        if (!HyperspaceMusic.isInside()) return;
        restoreDepth();
        greyscale(event);
        HyperspaceEdge.render(event);
        recolour(event);
    }

    // Fabulous graphics clear the screen's depth when they finish, but the water keeps a copy
    private static void restoreDepth() {
        Minecraft client = Minecraft.getInstance();
        RenderTarget water = client.levelRenderer.getTranslucentTarget();
        if (water == null) return;
        RenderTarget main = client.getMainRenderTarget();
        main.copyDepthFrom(water);
        main.bindWrite(false);
    }

    private static void greyscale(RenderLevelStageEvent event) {
        Minecraft client = Minecraft.getInstance();
        RenderTarget main = client.getMainRenderTarget();
        if (chain == null && !failed) loadEffect(client, main);
        if (chain == null) return;

        if (main.width != width || main.height != height) {
            chain.resize(main.width, main.height);
            width = main.width;
            height = main.height;
        }

        for (PostPass pass : ((PostChainAccessor) chain).hyperspace_wormholes$passes()) {
            HyperspaceEdge.setUniforms(pass.getEffect(), event);
        }
        chain.process(event.getPartialTick().getGameTimeDeltaPartialTick(false));
        // Straight back to the screen so its depth stays. Everything in colour still needs it
        Draw.copyColour(chain.getTempTarget("swap"), main);
        main.bindWrite(true);
        RenderSystem.enableDepthTest();
    }

    private static void loadEffect(Minecraft client, RenderTarget main) {
        try {
            chain = new PostChain(client.getTextureManager(), client.getResourceManager(), main,
                    Hyperspace.id("shaders/post/greyscale.json"));
        } catch (Exception e) {
            failed = true;
            Hyperspace.LOGGER.error("Couldn't load the Hyperspace greyscale effect", e);
        }
    }

    public static boolean isHidden(Entity entity) {
        return chain != null && !drawingColour && Hyperspace.inHyperspace(entity)
                && isColoured(entity, Minecraft.getInstance().gameRenderer.getMainCamera());
    }

    public static boolean isDrawingColour() {
        return drawingColour;
    }

    public static boolean shouldHoldParticles() {
        return chain != null && !drawingColour && HyperspaceMusic.isInside();
    }

    private static boolean isColoured(Entity entity, Camera camera) {
        if (entity instanceof Display.BlockDisplay || entity instanceof FallingBlockEntity || entity instanceof PrimedTnt) return false;
        if (entity == camera.getEntity() && !camera.isDetached()) return false;
        if (!(entity instanceof Display.ItemDisplay display)) return true;
        // Hoopa's rings are the only items that stay in colour. No state until their first tick
        Display.ItemDisplay.ItemRenderState state = display.itemRenderState();
        return state != null && Stream.of(ModItems.HOOPA_PORTAL, ModItems.HOOPA_PORTAL_CLOSED, ModItems.HOOPA_THROWN_RING)
                .anyMatch(ring -> state.itemStack().is(ring));
    }

    private static void recolour(RenderLevelStageEvent event) {
        Minecraft client = Minecraft.getInstance();
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 cam = event.getCamera().getPosition();
        EntityRenderDispatcher dispatcher = client.getEntityRenderDispatcher();
        MultiBufferSource.BufferSource buffers = client.renderBuffers().bufferSource();
        PoseStack pose = new PoseStack();

        Matrix4fStack view = RenderSystem.getModelViewStack();
        view.pushMatrix();
        view.set(event.getModelViewMatrix());
        RenderSystem.applyModelViewMatrix();
        client.gameRenderer.lightTexture().turnOnLightLayer();
        drawingColour = true;
        for (Entity entity : client.level.entitiesForRendering()) {
            if (!isColoured(entity, event.getCamera())) continue;
            if (event.getFrustum() != null && !dispatcher.shouldRender(entity, event.getFrustum(), cam.x, cam.y, cam.z)) continue;
            double x = Mth.lerp(partial, entity.xOld, entity.getX()) - cam.x;
            double y = Mth.lerp(partial, entity.yOld, entity.getY()) - cam.y;
            double z = Mth.lerp(partial, entity.zOld, entity.getZ()) - cam.z;
            float yaw = Mth.lerp(partial, entity.yRotO, entity.getYRot());
            dispatcher.render(entity, x, y, z, yaw, partial, pose, buffers, dispatcher.getPackedLightCoords(entity, partial));
        }
        buffers.endBatch();
        client.particleEngine.render(client.gameRenderer.lightTexture(), event.getCamera(), partial);
        drawingColour = false;
        client.gameRenderer.lightTexture().turnOffLightLayer();
        view.popMatrix();
        RenderSystem.applyModelViewMatrix();
    }
}
