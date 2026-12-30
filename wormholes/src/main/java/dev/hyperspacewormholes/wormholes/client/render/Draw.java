package dev.hyperspacewormholes.wormholes.client.render;

import com.mojang.blaze3d.pipeline.*;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import dev.hyperspacewormholes.wormholes.client.SmoothCurve;
import java.util.function.IntToDoubleFunction;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.lwjgl.opengl.*;

public final class Draw {
    public static final float[] WHITE = {1, 1, 1};

    public static BufferBuilder beginQuads() {
        return Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
    }

    public static void endQuads(BufferBuilder quads) {
        MeshData mesh = quads.build();
        if (mesh != null) BufferUploader.drawWithShader(mesh);
    }

    public static void setBlending(boolean additive) {
        if (additive) RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        else RenderSystem.defaultBlendFunc();
    }

    public static TextureTarget matchSize(@Nullable TextureTarget target, RenderTarget main, boolean depth) {
        if (target == null) return new TextureTarget(main.width, main.height, depth, Minecraft.ON_OSX);
        if (target.width != main.width || target.height != main.height) target.resize(main.width, main.height, Minecraft.ON_OSX);
        return target;
    }

    public static void copyColour(RenderTarget from, RenderTarget to) {
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, from.frameBufferId);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, to.frameBufferId);
        GlStateManager._glBlitFrameBuffer(0, 0, from.width, from.height, 0, 0, to.width, to.height,
                GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);
    }

    public static void addVertex(VertexConsumer out, Matrix4f pose, float x, float y, float z, float u, float v,
                                 float[] rgb, float alpha) {
        out.addVertex(pose, x, y, z).setUv(u, v).setColor(rgb[0], rgb[1], rgb[2], alpha);
    }

    public static void addSquare(VertexConsumer out, Matrix4f pose, float x, float y, float z, float half,
                                 float[] rgb, float alpha) {
        addVertex(out, pose, x - half, y - half, z, 0, 1, rgb, alpha);
        addVertex(out, pose, x + half, y - half, z, 1, 1, rgb, alpha);
        addVertex(out, pose, x + half, y + half, z, 1, 0, rgb, alpha);
        addVertex(out, pose, x - half, y + half, z, 0, 0, rgb, alpha);
    }

    public static float[] buildTable(int size, IntToDoubleFunction value) {
        float[] out = new float[size];
        for (int i = 0; i < size; i++) {
            out[i] = (float) value.applyAsDouble(i);
        }
        return out;
    }

    public static float smooth(float from, float to, float x) {
        return SmoothCurve.ease((x - from) / (to - from));
    }

    public static float[] toRgb(int colour) {
        return new float[]{(colour >> 16 & 255) / 255f, (colour >> 8 & 255) / 255f, (colour & 255) / 255f};
    }

    public static float[] whiten(float[] rgb, float by) {
        return new float[]{Mth.lerp(by, rgb[0], 1f), Mth.lerp(by, rgb[1], 1f), Mth.lerp(by, rgb[2], 1f)};
    }
}
