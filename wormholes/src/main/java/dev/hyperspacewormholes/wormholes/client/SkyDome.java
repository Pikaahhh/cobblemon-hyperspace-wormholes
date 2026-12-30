package dev.hyperspacewormholes.wormholes.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;

final class SkyDome {
    static final float RADIUS = 100;

    static Vector3f toDirection(float elevation, float bearing) {
        float flat = Mth.cos(elevation);
        return new Vector3f(flat * Mth.cos(bearing), Mth.sin(elevation), flat * Mth.sin(bearing));
    }

    static void begin() {
        AfterShaders.setSkyDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
    }

    static void end() {
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
    }

    static void draw(Matrix4f pose, int segments, float[] elevations, float[][] colours) {
        float[] fog = RenderSystem.getShaderFogColor();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder dome = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (int ring = 0; ring < elevations.length - 1; ring++) {
            float[] low = ring < 2 ? fog : colours[ring - 2];
            float[] high = ring < 1 ? fog : colours[ring - 1];
            float bottom = elevations[ring] * Mth.DEG_TO_RAD;
            float top = elevations[ring + 1] * Mth.DEG_TO_RAD;
            addBand(dome, pose, segments, 1, bottom, top, low, high);
        }
        BufferUploader.drawWithShader(dome.buildOrThrow());
    }

    static void addBand(VertexConsumer out, Matrix4f pose, int segments, float size, float bottom, float top,
                        float[] low, float[] high) {
        for (int s = 0; s < segments; s++) {
            float from = s * Mth.TWO_PI / segments;
            float to = (s + 1) * Mth.TWO_PI / segments;
            addVertex(out, pose, size, bottom, from, low);
            addVertex(out, pose, size, bottom, to, low);
            addVertex(out, pose, size, top, to, high);
            addVertex(out, pose, size, top, from, high);
        }
    }

    private static void addVertex(VertexConsumer buffer, Matrix4f pose, float size, float elevation, float bearing,
                                  float[] colour) {
        float flat = Mth.cos(elevation) * RADIUS * size;
        buffer.addVertex(pose, flat * Mth.cos(bearing), Mth.sin(elevation) * RADIUS * size, flat * Mth.sin(bearing))
                .setColor(colour[0], colour[1], colour[2], 1f);
    }
}
