package dev.hyperspacewormholes.wormholes.client.render;

import com.mojang.blaze3d.pipeline.*;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import dev.hyperspacewormholes.wormholes.client.AfterShaders;
import dev.hyperspacewormholes.wormholes.client.ShaderPacks;
import dev.hyperspacewormholes.wormholes.entity.WormholeEntity;
import dev.hyperspacewormholes.wormholes.ride.*;
import java.util.*;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

public class WormholeEntityRenderer extends EntityRenderer<WormholeEntity> {
    // The alpha of the water texture is 180, this is what gets through it
    private static final float SHARE_THROUGH_WATER = 1f - 180f / 255f;
    private static final float OPENING_TICKS = 20;
    private static final float FAINTEST = 0.002f;
    private static final List<Consumer<MultiBufferSource>> QUEUED_DRAWS = new ArrayList<>();
    private static @Nullable TextureTarget solidDepth;
    private static @Nullable TextureTarget frameDepth;
    private static boolean hasSolidDepth;

    public WormholeEntityRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(WormholeEntity entity, float yaw, float partialTick, PoseStack poseStack, MultiBufferSource buffers,
                       int light) {
        if (ShaderPacks.isInShadowPass()) return;
        float time = entity.tickCount + partialTick;
        float open = getOpenAmount(time);
        float radius = WormholeEntity.RADIUS * entity.getScale() * open;
        float closingTicks = entity.getClosingTicks(partialTick);
        boolean isClosing = closingTicks >= 0;
        float frame = closingTicks * WarpCloseLook.FRAMES_PER_TICK;
        float shownRadius = isClosing ? radius * WarpCloseLook.getHoleScale(frame) : radius;
        float alpha = isClosing ? open * WarpCloseLook.getHoleLight(frame) : open;

        Quaternionf facing = getFacing(entity);
        Quaternionf camera = new Quaternionf(entityRenderDispatcher.cameraOrientation());
        Matrix4f pose = new Matrix4f(poseStack.last().pose()).translate(0, WormholeEntity.SIZE / 2, 0);
        int rings = entity.getRings();
        WormholeKind type = entity.getKind();
        boolean rainbow = entity.isRainbow();
        RideLegend legend = entity.getEnteredBy();
        QUEUED_DRAWS.add(target -> {
            if (alpha > FAINTEST) {
                WormholeVisual.draw(target, pose, facing, camera, time, shownRadius, rings, type, rainbow, alpha);
            }
            if (isClosing) {
                VertexConsumer out = target.getBuffer(WarpRenderTypes.additive(WarpTextures.CLOSING));
                WarpCloseLook.drawInWorld(out, pose, radius, frame, legend, type, rainbow, time);
            }
        });
    }

    private static float getOpenAmount(float time) {
        float shut = 1 - Math.min(1f, time / OPENING_TICKS);
        return 1 - shut * shut * shut;
    }

    private static Quaternionf getFacing(WormholeEntity entity) {
        float yaw = entity.getYRot() * Mth.DEG_TO_RAD;
        float pitch = entity.getXRot() * Mth.DEG_TO_RAD;
        float flat = Mth.cos(pitch);
        return new Quaternionf().rotationTo(0, 0, 1, -Mth.sin(yaw) * flat, -Mth.sin(pitch), Mth.cos(yaw) * flat);
    }

    public static void clearQueued() {
        QUEUED_DRAWS.clear();
        hasSolidDepth = false;
    }

    public static void saveSolidDepth(WorldRenderContext context) {
        if (QUEUED_DRAWS.isEmpty()) return;
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        solidDepth = Draw.matchSize(solidDepth, main, true);
        solidDepth.copyDepthFrom(main);
        main.bindWrite(false);
        hasSolidDepth = true;
    }

    public static void drawLast(WorldRenderContext context) {
        if (!ShaderPacks.isInUse()) drawFinished(context);
    }

    public static void drawFinished(WorldRenderContext context) {
        if (!QUEUED_DRAWS.isEmpty()) AfterShaders.drawInCameraView(context, WormholeEntityRenderer::drawSplit);
        clearQueued();
    }

    // Drawn twice, dim behind the water and bright where there isn't any
    private static void drawSplit() {
        Minecraft mc = Minecraft.getInstance();
        RenderTarget main = mc.getMainRenderTarget();
        boolean isFabulous = Minecraft.useShaderTransparency();
        RenderTarget water = isFabulous ? mc.levelRenderer.getTranslucentTarget() : main;
        // Fabulous graphics can be missing its targets for a moment after you turn it on
        if (!hasSolidDepth || water == null) {
            drawQueued(1f);
            return;
        }
        frameDepth = Draw.matchSize(frameDepth, main, true);
        frameDepth.copyDepthFrom(main);
        try {
            if (isFabulous) main.copyDepthFrom(water);
            main.bindWrite(false);
            drawQueued(1f - SHARE_THROUGH_WATER);
            main.copyDepthFrom(solidDepth);
            main.bindWrite(false);
            drawQueued(SHARE_THROUGH_WATER);
        } finally {
            main.copyDepthFrom(frameDepth);
            main.bindWrite(false);
        }
    }

    private static void drawQueued(float share) {
        MultiBufferSource.BufferSource buffers = AfterShaders.getBuffers();
        RenderSystem.setShaderColor(share, share, share, 1f);
        try {
            QUEUED_DRAWS.forEach(draw -> draw.accept(buffers));
            buffers.endBatch();
        } finally {
            RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        }
    }

    @Override
    public ResourceLocation getTextureLocation(WormholeEntity entity) {
        return WarpTextures.FUNNEL;
    }
}
