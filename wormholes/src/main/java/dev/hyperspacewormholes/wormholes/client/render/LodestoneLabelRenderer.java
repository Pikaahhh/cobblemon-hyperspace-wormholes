package dev.hyperspacewormholes.wormholes.client.render;

import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import dev.hyperspacewormholes.wormholes.lodestone.LodestoneBlockEntity;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.blockentity.*;
import net.minecraft.util.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;
import org.joml.Matrix4f;

public class LodestoneLabelRenderer implements BlockEntityRenderer<LodestoneBlockEntity> {
    private static final double RANGE = 7;
    private static final float HEIGHT = 1.3f;
    private static final float FADE_TICKS = 4;
    private static final int MAX_WIDTH = 200;
    private static final int BACKGROUND_ALPHA = 0x40;

    private final Font font;

    public LodestoneLabelRenderer(BlockEntityRendererProvider.Context context) {
        font = context.getFont();
    }

    private static boolean isLookedAt(LodestoneBlockEntity lodestone, float partialTick) {
        Entity viewer = Minecraft.getInstance().getCameraEntity();
        Vec3 eye = viewer.getEyePosition(partialTick);
        if (eye.distanceToSqr(Vec3.atCenterOf(lodestone.getBlockPos())) > (RANGE + 1) * (RANGE + 1)) return false;
        Vec3 end = eye.add(viewer.getViewVector(partialTick).scale(RANGE));
        BlockHitResult hit = lodestone.getLevel().clip(
                new ClipContext(eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, viewer));
        return hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(lodestone.getBlockPos());
    }

    @Override
    public void render(LodestoneBlockEntity lodestone, float partialTick, PoseStack pose, MultiBufferSource buffers, int light,
                       int overlay) {
        // Other mods can draw blocks that aren't in a world
        if (lodestone.getLevel() == null || !lodestone.hasCustomName()) return;
        updateFade(lodestone, partialTick);
        if (lodestone.labelFade <= 0) return;
        List<FormattedCharSequence> lines = font.split(lodestone.getCustomName(), MAX_WIDTH);
        if (lines.isEmpty()) return;

        int height = lines.size() * (font.lineHeight + 1) - 1;
        int width = 0;
        for (FormattedCharSequence line : lines) width = Math.max(width, font.width(line));
        pose.pushPose();
        pose.translate(0.5, HEIGHT, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(180 - Minecraft.getInstance().gameRenderer.getMainCamera().getYRot()));
        pose.scale(0.025f, -0.025f, 0.025f);
        pose.translate(1 - width / 2f, -height, 0);
        drawBackground(pose.last().pose(), buffers, width, height, lodestone.labelFade);
        drawText(pose.last().pose(), buffers, lines, width, lodestone.labelFade);
        pose.popPose();
    }

    private static void updateFade(LodestoneBlockEntity lodestone, float partialTick) {
        double tick = lodestone.getLevel().getGameTime() + (double) partialTick;
        float change = (float) (tick - lodestone.labelUpdatedAt) / FADE_TICKS;
        if (!isLookedAt(lodestone, partialTick)) change = -change;
        lodestone.labelFade = Mth.clamp(lodestone.labelFade + change, 0, 1);
        lodestone.labelUpdatedAt = tick;
    }

    private static void drawBackground(Matrix4f pose, MultiBufferSource buffers, int width, int height, float fade) {
        int colour = Math.round(fade * BACKGROUND_ALPHA) << 24;
        VertexConsumer out = buffers.getBuffer(RenderType.textBackground());
        out.addVertex(pose, -1, -1, 0).setColor(colour).setLight(LightTexture.FULL_BRIGHT);
        out.addVertex(pose, -1, height, 0).setColor(colour).setLight(LightTexture.FULL_BRIGHT);
        out.addVertex(pose, width, height, 0).setColor(colour).setLight(LightTexture.FULL_BRIGHT);
        out.addVertex(pose, width, -1, 0).setColor(colour).setLight(LightTexture.FULL_BRIGHT);
    }

    private void drawText(Matrix4f pose, MultiBufferSource buffers, List<FormattedCharSequence> lines, int width, float fade) {
        // Text with almost no alpha comes out solid
        int colour = Math.max(4, Math.round(fade * 255)) << 24 | 0xFFFFFF;
        for (int i = 0; i < lines.size(); i++) {
            FormattedCharSequence line = lines.get(i);
            float x = (width - font.width(line)) / 2f;
            float y = i * (font.lineHeight + 1);
            font.drawInBatch(line, x, y, colour, false, pose, buffers, Font.DisplayMode.POLYGON_OFFSET, 0,
                    LightTexture.FULL_BRIGHT);
        }
    }

    @Override
    public int getViewDistance() {
        return 32;
    }
}
