package dev.hyperspacewormholes.wormholes.client.render;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.hyperspacewormholes.wormholes.client.ShaderPacks;
import dev.hyperspacewormholes.wormholes.entity.WormholeEntity;
import dev.hyperspacewormholes.wormholes.ride.RideLegend;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Draws wormholes in the world: the funnel opening, and closing with its light (WarpCloseLook). They're queued and drawn
 * at the end of the frame in two parts: one against the depth with water in it, and WATER_SHOWS of it against the solid
 * depth saved before water (saveSolidDepth). So water behind a wormhole never covers it and water in front tints it.
 * With a shader pack it's drawn whole after translucent terrain. Never culled, so Entity Culling can't drop a way home
 * whose box is mostly in rock. Skipped in a shader pack's shadow pass, or BSL shows a second wormhole that follows the
 * player around.
 */
public class WormholeEntityRenderer extends EntityRenderer<WormholeEntity> {
    private static final float WATER_SHOWS = 1f - 180f / 255f;
    private static final List<Consumer<MultiBufferSource>> QUEUED = new ArrayList<>();
    private static @Nullable TextureTarget solidDepth;
    private static @Nullable TextureTarget frameDepth;
    private static boolean solidSaved;

    public WormholeEntityRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0;
    }

    @Override
    public void render(WormholeEntity entity, float yaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffers, int light) {
        if (ShaderPacks.inShadowPass()) return;
        WarpTextures.ensureReady();
        WarpCloseTextures.ensureReady();
        float time = entity.tickCount + partialTick;
        float open = Math.min(1f, time / 20f);
        open = 1 - (1 - open) * (1 - open) * (1 - open);
        float closingFor = entity.closingFor(partialTick);
        float frame = closingFor < 0 ? -1f : closingFor * WarpCloseLook.FRAMES_PER_TICK;

        float yawRad = entity.getYRot() * Mth.DEG_TO_RAD, pitch = entity.getXRot() * Mth.DEG_TO_RAD;
        float flat = Mth.cos(pitch);
        Quaternionf facing = new Quaternionf().rotationTo(0, 0, 1,
                -Mth.sin(yawRad) * flat, -Mth.sin(pitch), Mth.cos(yawRad) * flat);

        Matrix4f pose = new Matrix4f(poseStack.last().pose()).translate(0, WormholeEntity.SIZE / 2, 0);
        Quaternionf camera = new Quaternionf(entityRenderDispatcher.cameraOrientation());
        float radius = WormholeEntity.RADIUS * entity.getScale() * open;
        float shown = frame < 0 ? radius : radius * WarpCloseLook.holeScale(frame);
        float alpha = frame < 0 ? open : open * WarpCloseLook.holeLight(frame);
        int rings = entity.getRings();
        var type = entity.getWormholeType();
        boolean rainbow = entity.isRainbow();
        RideLegend legend = entity.enteredBy();
        QUEUED.add(target -> {
            if (alpha > 0.002f) WormholeVisual.draw(target, pose, facing, camera, time, shown, rings, type, rainbow, alpha);
            if (frame >= 0) {
                WarpCloseLook.drawInWorld(target.getBuffer(WarpRenderTypes.additive(WarpCloseTextures.SHEET)), pose, radius,
                        frame, legend, type, rainbow, time);
            }
        });
    }

    public static void clearQueued() {
        QUEUED.clear();
        solidSaved = false;
    }

    public static void saveSolidDepth(WorldRenderContext context) {
        if (QUEUED.isEmpty() || ShaderPacks.inUse()) return;
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        solidDepth = sized(solidDepth, main);
        solidDepth.copyDepthFrom(main);
        main.bindWrite(false);
        solidSaved = true;
    }

    public static void drawAfterWater(WorldRenderContext context) {
        if (ShaderPacks.inUse()) {
            draw(1f);
            QUEUED.clear();
        }
    }

    public static void drawLast(WorldRenderContext context) {
        if (ShaderPacks.inUse() || QUEUED.isEmpty()) return;
        ShaderPacks.inCameraView(context, WormholeEntityRenderer::drawSplit);
        QUEUED.clear();
        solidSaved = false;
    }

    private static void drawSplit() {
        Minecraft mc = Minecraft.getInstance();
        RenderTarget main = mc.getMainRenderTarget();
        RenderTarget water = Minecraft.useShaderTransparency() ? mc.levelRenderer.getTranslucentTarget() : null;
        if (!solidSaved || solidDepth == null || (Minecraft.useShaderTransparency() && water == null)) {
            draw(1f);
            return;
        }
        frameDepth = sized(frameDepth, main);
        frameDepth.copyDepthFrom(main);
        try {
            if (water != null) main.copyDepthFrom(water);
            main.bindWrite(false);
            draw(1f - WATER_SHOWS);
            main.copyDepthFrom(solidDepth);
            main.bindWrite(false);
            draw(WATER_SHOWS);
        } finally {
            main.copyDepthFrom(frameDepth);
            main.bindWrite(false);
        }
    }

    private static void draw(float share) {
        if (QUEUED.isEmpty()) return;
        MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        RenderSystem.setShaderColor(share, share, share, 1f);
        try {
            QUEUED.forEach(draw -> draw.accept(buffers));
            buffers.endBatch();
        } finally {
            RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        }
    }

    private static TextureTarget sized(@Nullable TextureTarget target, RenderTarget main) {
        if (target == null) return new TextureTarget(main.width, main.height, true, Minecraft.ON_OSX);
        if (target.width != main.width || target.height != main.height) target.resize(main.width, main.height, Minecraft.ON_OSX);
        return target;
    }

    @Override
    public ResourceLocation getTextureLocation(WormholeEntity entity) {
        return WarpTextures.FUNNEL;
    }
}
