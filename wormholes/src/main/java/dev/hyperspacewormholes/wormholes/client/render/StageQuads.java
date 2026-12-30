package dev.hyperspacewormholes.wormholes.client.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;

// Flat textures and plain colours for the mode screen, GuiGraphics can't repeat a texture or add its light
final class StageQuads {
    private static final float INVISIBLE = 0.004f;

    Matrix4f pose = new Matrix4f();

    static BufferBuilder beginTextured(ResourceLocation texture, boolean additive) {
        AbstractTexture loaded = Minecraft.getInstance().getTextureManager().getTexture(texture);
        loaded.setFilter(false, false);
        loaded.bind();
        RenderSystem.texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL11.GL_REPEAT);
        RenderSystem.texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL11.GL_REPEAT);
        RenderSystem.setShaderTexture(0, texture);
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.disableDepthTest();
        RenderSystem.enableBlend();
        Draw.setBlending(additive);
        return Draw.beginQuads();
    }

    static void endTextured(BufferBuilder out) {
        Draw.endQuads(out);
        Draw.setBlending(false);
        RenderSystem.disableBlend();
        RenderSystem.enableDepthTest();
    }

    void addTextured(BufferBuilder out, float x0, float y0, float x1, float y1, float u0, float v0, float u1, float v1,
                     float[] colour, float alpha) {
        Draw.addVertex(out, pose, x0, y0, 0, u0, v0, colour, alpha);
        Draw.addVertex(out, pose, x0, y1, 0, u0, v1, colour, alpha);
        Draw.addVertex(out, pose, x1, y1, 0, u1, v1, colour, alpha);
        Draw.addVertex(out, pose, x1, y0, 0, u1, v0, colour, alpha);
    }

    static BufferBuilder beginFills(boolean additive) {
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.enableBlend();
        Draw.setBlending(additive);
        return Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
    }

    static void endFills(BufferBuilder out) {
        Draw.endQuads(out);
        Draw.setBlending(false);
        RenderSystem.disableBlend();
    }

    void addFill(BufferBuilder out, int x, int y, int width, int height, float[] colour, float alpha) {
        if (!isVisible(alpha) || width <= 0 || height <= 0) return;
        out.addVertex(pose, x, y, 0).setColor(colour[0], colour[1], colour[2], alpha);
        out.addVertex(pose, x, y + height, 0).setColor(colour[0], colour[1], colour[2], alpha);
        out.addVertex(pose, x + width, y + height, 0).setColor(colour[0], colour[1], colour[2], alpha);
        out.addVertex(pose, x + width, y, 0).setColor(colour[0], colour[1], colour[2], alpha);
    }

    static boolean isVisible(float alpha) {
        return alpha > INVISIBLE;
    }
}
