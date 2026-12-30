package dev.hyperspacewormholes.wormholes.client;

import static dev.hyperspacewormholes.wormholes.client.SkyDome.*;
import static dev.hyperspacewormholes.wormholes.client.render.Draw.toRgb;

import com.mojang.blaze3d.platform.GlStateManager.*;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;

public final class UltraForestSky {
    private static final float[] ELEVATIONS = {-90, 0, 8, 28, 55, 78, 90};
    private static final float[][] COLOURS =
            {toRgb(0x3E6B5E), toRgb(0x4F93A8), toRgb(0x6FB6D8), toRgb(0x9ACFEA), toRgb(0xB4DDF0)};
    private static final float[] SUN = toRgb(0xFFF9E8);
    private static final float[] GLOW = toRgb(0xFFE9B8);
    private static final float[] CLOUD = toRgb(0xFFFFFF);
    private static final int CLOUDS = 14;

    public static void render(WorldRenderContext context) {
        Matrix4f pose = context.positionMatrix();
        begin();
        SkyDome.draw(pose, 48, ELEVATIONS, COLOURS);
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(SourceFactor.SRC_ALPHA, DestFactor.ONE);
        Vector3f sun = toDirection(84 * Mth.DEG_TO_RAD, Mth.PI);
        BufferBuilder light = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        addDisc(light, pose, sun, 30 * Mth.DEG_TO_RAD, 1, 32, GLOW, 0.07f, 0f);
        addDisc(light, pose, sun, 9 * Mth.DEG_TO_RAD, 1, 32, GLOW, 0.16f, 0f);
        addDisc(light, pose, sun, 3.2f * Mth.DEG_TO_RAD, 1, 32, SUN, 1f, 0.85f);
        float partialTick = context.tickCounter().getGameTimeDeltaPartialTick(false);
        float days = (float) ((context.world().getGameTime() % 240000L) + partialTick) / 24000f;
        addClouds(light, pose, days);
        BufferUploader.drawWithShader(light.buildOrThrow());
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        end();
    }

    private static void addClouds(BufferBuilder buffer, Matrix4f pose, float days) {
        for (int i = 0; i < CLOUDS; i++) {
            float seed = i * 0.6180339f;
            float lapsADay = 0.6f + 0.4f * Mth.frac(seed * 7.1f);
            float bearing = (seed * Mth.TWO_PI + days * Mth.TWO_PI * lapsADay) % Mth.TWO_PI;
            float elevation = (48 + 38 * Mth.frac(seed * 3.7f)) * Mth.DEG_TO_RAD;
            float size = (5 + 7 * Mth.frac(seed * 5.3f)) * Mth.DEG_TO_RAD;
            float alpha = 0.16f + 0.12f * Mth.frac(seed * 9.1f);
            addDisc(buffer, pose, toDirection(elevation, bearing), size, 3, 24, CLOUD, alpha, 0f);
        }
    }

    private static void addDisc(BufferBuilder buffer, Matrix4f pose, Vector3f middle, float radius, float stretch, int segments,
                                float[] colour, float centre, float edge) {
        Vector3f up = Math.abs(middle.y) > 0.99f ? new Vector3f(1, 0, 0) : new Vector3f(0, 1, 0);
        Vector3f across = new Vector3f(middle).cross(up).normalize();
        Vector3f along = new Vector3f(across).cross(middle).normalize();
        float reach = (float) Math.tan(radius);
        for (int s = 0; s < segments; s++) {
            addVertex(buffer, pose, middle, colour, centre);
            for (int side = s; side <= s + 1; side++) {
                float angle = side * Mth.TWO_PI / segments;
                Vector3f rim = new Vector3f(middle)
                        .add(new Vector3f(across).mul(Mth.cos(angle) * reach * stretch))
                        .add(new Vector3f(along).mul(Mth.sin(angle) * reach)).normalize();
                addVertex(buffer, pose, rim, colour, edge);
            }
        }
    }

    private static void addVertex(BufferBuilder buffer, Matrix4f pose, Vector3f dir, float[] colour, float alpha) {
        buffer.addVertex(pose, dir.x * RADIUS, dir.y * RADIUS, dir.z * RADIUS).setColor(colour[0], colour[1], colour[2], alpha);
    }
}
