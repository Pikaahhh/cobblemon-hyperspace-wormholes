package dev.hyperspacewormholes.hyperspace;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import dev.hyperspacewormholes.wormholes.client.AfterShaders;
import dev.hyperspacewormholes.wormholes.client.ShaderPacks;
import java.util.*;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;
import org.joml.Matrix4f;

public class RiftRenderer extends EntityRenderer<Rift> {
    private static final float WALL_OFFSET = 0.28f;
    private static final float LOCKED_SCALE = 0.4f;
    private static final double LABEL_RANGE = 7;
    private static final double LOOK_RADIUS = 13 * RiftCanvas.PIXEL;
    private static final float LABEL_Y = 1;
    private static final float LABEL_OFFSET = -0.26f;
    private static final float LABEL_FADE = 4;
    private static final int LABEL_WIDTH = 200;
    private static final int LABEL_BACKGROUND = 0x40;
    private static final float TEXT_SCALE = 0.025f;
    private static final int MIN_TEXT_ALPHA = 4;
    private static final List<Consumer<MultiBufferSource>> queuedDraws = new ArrayList<>();

    public static void register() {
        WorldRenderEvents.START.register(context -> queuedDraws.clear());
        AfterShaders.register(context -> {
            if (queuedDraws.isEmpty()) return;
            MultiBufferSource.BufferSource buffers = AfterShaders.getBuffers();
            RenderSystem.polygonOffset(-1, -4);
            RenderSystem.enablePolygonOffset();
            queuedDraws.forEach(draw -> draw.accept(buffers));
            buffers.endBatch();
            RenderSystem.polygonOffset(0, 0);
            RenderSystem.disablePolygonOffset();
            queuedDraws.clear();
        });
    }

    public RiftRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius = 0;
    }

    @Override
    public boolean shouldRender(Rift rift, Frustum frustum, double x, double y, double z) {
        return rift.shouldRender(x, y, z);
    }

    @Override
    public ResourceLocation getTextureLocation(Rift rift) {
        return RiftCanvas.HOLE.id();
    }

    @Override
    public void render(Rift rift, float entityYaw, float partialTicks, PoseStack pose, MultiBufferSource buffers, int light) {
        if (ShaderPacks.isInShadowPass()) return;
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(-rift.getYRot()));
        pose.translate(0, 0, -WALL_OFFSET);
        if (ShaderPacks.isInUse()) {
            // Shader packs change the colours if this gets drawn before them
            PoseStack later = new PoseStack();
            later.last().pose().set(pose.last().pose());
            queuedDraws.add(target -> drawRift(rift, partialTicks, later, target));
        } else {
            drawRift(rift, partialTicks, pose, buffers);
        }
        pose.popPose();

        double now = rift.level().getGameTime() + (double) partialTicks;
        float fadeStep = (float) (now - rift.labelUpdatedAt) / LABEL_FADE;
        rift.labelFade = Mth.clamp(rift.labelFade + (isLookedAt(rift, partialTicks) ? fadeStep : -fadeStep), 0, 1);
        rift.labelUpdatedAt = now;
        if (rift.labelFade > 0) drawLabel(rift, pose, buffers);
        super.render(rift, entityYaw, partialTicks, pose, buffers, light);
    }

    private static void drawRift(Rift rift, float partialTicks, PoseStack pose, MultiBufferSource buffers) {
        double tick = rift.level().getGameTime() + (double) partialTicks;
        // Starts over every day because a float can't hold the full time with the ticks in between
        float now = rift.level().getGameTime() % 24000 + partialTicks;
        float time = rift.keepSteady((float) (tick - rift.getStartTime()));
        float endedTicks = -1;
        if (rift.getEndTime() != 0) endedTicks = (float) (tick - rift.getEndTime());
        int seed = rift.getUUID().hashCode();

        int beat = (int) (now / 2);
        int shakeX = 0;
        int shakeY = 0;
        if (rift.isUnstable() && RiftEffects.hash(seed, beat, 8, 0) < 0.3f) {
            shakeX = RiftEffects.hash(seed, beat, 9, 0) < 0.5f ? -1 : 1;
            shakeY = RiftEffects.hash(seed, beat, 10, 0) < 0.5f ? -1 : 1;
        }
        pose.pushPose();
        pose.translate(shakeX * RiftCanvas.PIXEL, shakeY * RiftCanvas.PIXEL, 0);
        RiftEffects effects = new RiftEffects(new RiftCanvas(pose.last().pose(), buffers), time, now, seed);
        if (rift.isPortal()) {
            effects.drawPortal(endedTicks, rift.isUnstable(), getLockScale(rift, tick));
        } else {
            boolean isStirred = rift.getStirredTime() != 0 && tick - rift.getStirredTime() < Rift.STIR_TICKS;
            float ticksLeft = endedTicks < 0 ? Float.MAX_VALUE : Rift.FADE_TICKS - endedTicks;
            effects.drawDistortion(ticksLeft, isStirred);
        }
        pose.popPose();
    }

    private static float getLockScale(Rift rift, double tick) {
        float progress = 1;
        if (rift.getLockedTime() != 0) progress = Mth.clamp((float) (tick - rift.getLockedTime()) / Rift.LOCK_TICKS, 0, 1);
        return rift.isLocked() ? Mth.lerp(progress, 1, LOCKED_SCALE) : Mth.lerp(progress, LOCKED_SCALE, 1);
    }

    private static boolean isLookedAt(Rift rift, float partialTicks) {
        Entity viewer = Minecraft.getInstance().getCameraEntity();
        if (viewer == null || rift.isPortal() || rift.getEndTime() != 0) return false;
        Vec3 normal = Vec3.directionFromRotation(0, rift.getYRot());
        Vec3 middle = rift.position().subtract(normal.scale(WALL_OFFSET));
        Vec3 eye = viewer.getEyePosition(partialTicks);
        Vec3 look = viewer.getViewVector(partialTicks);
        double facing = look.dot(normal);
        double along = middle.subtract(eye).dot(normal) / facing;
        if (eye.distanceToSqr(middle) > LABEL_RANGE * LABEL_RANGE || facing >= 0 || along <= 0) return false;
        Vec3 hit = eye.add(look.scale(along));
        if (hit.distanceToSqr(middle) >= LOOK_RADIUS * LOOK_RADIUS) return false;
        ClipContext sight = new ClipContext(eye, hit, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, viewer);
        return rift.level().clip(sight).getType() == HitResult.Type.MISS;
    }

    private void drawLabel(Rift rift, PoseStack pose, MultiBufferSource buffers) {
        Font font = getFont();
        List<FormattedCharSequence> lines = font.split(rift.getLabel(), LABEL_WIDTH);
        if (lines.isEmpty()) return;
        int width = lines.stream().mapToInt(font::width).max().getAsInt();
        int height = lines.size() * (font.lineHeight + 1) - 1;
        float yaw = rift.getYRot() * Mth.DEG_TO_RAD;
        pose.pushPose();
        pose.translate(-Mth.sin(yaw) * LABEL_OFFSET, LABEL_Y, Mth.cos(yaw) * LABEL_OFFSET);
        pose.mulPose(Axis.YP.rotationDegrees(-rift.getYRot()));
        pose.scale(TEXT_SCALE, -TEXT_SCALE, TEXT_SCALE);
        pose.translate(1 - width / 2f, -height, 0);

        Matrix4f matrix = pose.last().pose();
        int background = Math.round(rift.labelFade * LABEL_BACKGROUND) << 24;
        VertexConsumer consumer = buffers.getBuffer(RenderType.textBackground());
        for (int[] corner : new int[][]{{-1, -1}, {-1, height}, {width, height}, {width, -1}}) {
            consumer.addVertex(matrix, corner[0], corner[1], 0).setColor(background).setLight(LightTexture.FULL_BRIGHT);
        }

        int colour = Math.max(MIN_TEXT_ALPHA, Math.round(rift.labelFade * 255)) << 24 | 0xFFFFFF;
        for (int i = 0; i < lines.size(); i++) {
            float x = (width - font.width(lines.get(i))) / 2f;
            font.drawInBatch(lines.get(i), x, i * (font.lineHeight + 1), colour, false, matrix, buffers, Font.DisplayMode.POLYGON_OFFSET, 0,
                    LightTexture.FULL_BRIGHT);
        }
        pose.popPose();
    }
}
