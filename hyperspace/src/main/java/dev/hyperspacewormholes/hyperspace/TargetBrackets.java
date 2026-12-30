package dev.hyperspacewormholes.hyperspace;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.joml.Quaternionf;

public class TargetBrackets {
    private static final float ARC = 0.9f; // How far up and down each bracket goes, in radians
    private static final float PIXEL = 0.0625f;
    private static final float FULL_SIZE_DISTANCE = 6;
    private static final int PULSE_TICKS = 20, PULSE_PIXELS = 2;
    private static final float MONITOR_RADIUS = 0.8f;
    private static final float RADIUS_PER_BLOCK = 0.6f, RADIUS_GAP = 0.2f;
    private static final float FORWARD = 0.05f;
    private static final int COLOUR = 0xE6FFFFFF;

    static void render(WorldRenderContext context) {
        Minecraft mc = Minecraft.getInstance();
        BlockPos monitor = QuickBattleTargeting.monitor;
        int targetId = QuickBattleTargeting.targetId;
        Entity target = null;
        if (targetId >= 0) target = mc.level.getEntity(targetId);
        if (monitor == null && !(target instanceof PokemonEntity)) return;
        float partialTick = context.tickCounter().getGameTimeDeltaPartialTick(false);
        Vec3 cameraPos = context.camera().getPosition();
        Vec3 pos = monitor != null ? Vec3.atCenterOf(monitor) : target.getPosition(partialTick).add(0, target.getBbHeight() / 2, 0);
        float radius = MONITOR_RADIUS;
        if (monitor == null) radius = Math.max(target.getBbWidth(), target.getBbHeight()) * RADIUS_PER_BLOCK + RADIUS_GAP;
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        Matrix4fStack view = RenderSystem.getModelViewStack();
        view.pushMatrix();
        view.set(context.positionMatrix());
        RenderSystem.applyModelViewMatrix();
        PoseStack pose = new PoseStack();
        pose.translate(pos.x - cameraPos.x, pos.y - cameraPos.y, pos.z - cameraPos.z);
        draw(pose, buffers, mc.getEntityRenderDispatcher().cameraOrientation(),
                (float) pos.distanceTo(cameraPos), radius, mc.level.getGameTime() + partialTick);
        buffers.endBatch(RenderType.debugQuads());
        view.popMatrix();
        RenderSystem.applyModelViewMatrix();
    }

    static void draw(PoseStack pose, MultiBufferSource buffers, Quaternionf camera, float distance, float radius, float time) {
        pose.pushPose();
        pose.mulPose(camera);
        Matrix4f matrix = pose.last().pose();
        VertexConsumer buffer = buffers.getBuffer(RenderType.debugQuads());
        float pixel = PIXEL * Math.max(1f, distance / FULL_SIZE_DISTANCE);
        boolean isWide = (int) (time / PULSE_TICKS) % 2 != 0;
        float inner = isWide ? radius + PULSE_PIXELS * pixel : radius;
        int cells = Mth.ceil((inner + pixel) / pixel);
        for (int i = -cells; i <= cells; i++) {
            for (int j = -cells; j <= cells; j++) {
                float x = (i + 0.5f) * pixel, y = (j + 0.5f) * pixel;
                float fromMiddle = Mth.sqrt(x * x + y * y);
                if (fromMiddle < inner || fromMiddle >= inner + pixel) continue;
                if (Math.abs(Mth.atan2(y, Math.abs(x))) > ARC) continue;
                drawSquare(matrix, buffer, i * pixel, j * pixel, pixel);
            }
        }
        pose.popPose();
    }

    private static void drawSquare(Matrix4f matrix, VertexConsumer buffer, float x, float y, float size) {
        buffer.addVertex(matrix, x, y, FORWARD).setColor(COLOUR);
        buffer.addVertex(matrix, x + size, y, FORWARD).setColor(COLOUR);
        buffer.addVertex(matrix, x + size, y + size, FORWARD).setColor(COLOUR);
        buffer.addVertex(matrix, x, y + size, FORWARD).setColor(COLOUR);
    }
}
