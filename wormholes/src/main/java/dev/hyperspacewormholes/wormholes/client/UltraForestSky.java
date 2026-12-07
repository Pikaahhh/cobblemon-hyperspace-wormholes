package dev.hyperspacewormholes.wormholes.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.platform.GlStateManager;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * The Ultra Forest's sky: misty green at the horizon fading to a soft blue overhead, with a sun where the light shafts
 * come from and slow drifting clouds. Mostly seen through the holes in the leaf roof.
 */
public final class UltraForestSky {
    private static final float RADIUS = 100;
    private static final int SEGMENTS = 48;
    private static final float[] ELEVATIONS = {-90, 0, 8, 28, 55, 78, 90};
    private static final float[][] COLOURS = {null, null, rgb(0x3E6B5E), rgb(0x4F93A8), rgb(0x6FB6D8), rgb(0x9ACFEA), rgb(0xB4DDF0)};
    /** The sun: west of overhead by as much as the light shafts lean. */
    private static final float SUN_ELEVATION = 84 * Mth.DEG_TO_RAD, SUN_BEARING = Mth.PI;
    private static final float[] SUN = rgb(0xFFF9E8), GLOW = rgb(0xFFE9B8), CLOUD = rgb(0xFFFFFF);
    private static final int CLOUDS = 14;

    private UltraForestSky() {}

    public static void render(WorldRenderContext context) {
        float[] fog = RenderSystem.getShaderFogColor();
        Matrix4f pose = context.positionMatrix();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder dome = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (int ring = 0; ring < ELEVATIONS.length - 1; ring++) {
            float[] low = COLOURS[ring] == null ? fog : COLOURS[ring], high = COLOURS[ring + 1] == null ? fog : COLOURS[ring + 1];
            float a0 = ELEVATIONS[ring] * Mth.DEG_TO_RAD, a1 = ELEVATIONS[ring + 1] * Mth.DEG_TO_RAD;
            for (int s = 0; s < SEGMENTS; s++) {
                float b0 = s * Mth.TWO_PI / SEGMENTS, b1 = (s + 1) * Mth.TWO_PI / SEGMENTS;
                vertex(dome, pose, a0, b0, low, 1);
                vertex(dome, pose, a0, b1, low, 1);
                vertex(dome, pose, a1, b1, high, 1);
                vertex(dome, pose, a1, b0, high, 1);
            }
        }
        draw(dome);
        // the sun, its glow and the clouds are light added onto the sky
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        Vector3f sun = direction(SUN_ELEVATION, SUN_BEARING);
        BufferBuilder light = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        disc(light, pose, sun, 30 * Mth.DEG_TO_RAD, GLOW, 0.07f, 0f);
        disc(light, pose, sun, 9 * Mth.DEG_TO_RAD, GLOW, 0.16f, 0f);
        disc(light, pose, sun, 3.2f * Mth.DEG_TO_RAD, SUN, 1f, 0.85f);
        // cloud wisps drifting slowly east
        float t = (float) ((context.world().getGameTime() % 240000L) + context.tickCounter().getGameTimeDeltaPartialTick(false)) / 24000f;
        for (int i = 0; i < CLOUDS; i++) {
            float seed = i * 0.6180339f;
            float bearing = (seed * Mth.TWO_PI + t * Mth.TWO_PI * (0.6f + 0.4f * frac(seed * 7.1f))) % Mth.TWO_PI;
            float elevation = (48 + 38 * frac(seed * 3.7f)) * Mth.DEG_TO_RAD;
            float size = (5 + 7 * frac(seed * 5.3f)) * Mth.DEG_TO_RAD;
            wisp(light, pose, direction(elevation, bearing), size, 0.16f + 0.12f * frac(seed * 9.1f));
        }
        draw(light);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
    }

    private static void draw(BufferBuilder builder) {
        MeshData mesh = builder.build();
        if (mesh != null) BufferUploader.drawWithShader(mesh);
    }

    /** A round soft light at dir, radius in radians: alpha centre in the middle fading to edge at the rim. */
    private static void disc(BufferBuilder b, Matrix4f pose, Vector3f dir, float radius, float[] c, float centre, float edge) {
        Vector3f[] frame = frame(dir);
        int n = 32;
        for (int s = 0; s < n; s++) {
            float a0 = s * Mth.TWO_PI / n, a1 = (s + 1) * Mth.TWO_PI / n;
            put(b, pose, dir, c, centre);
            put(b, pose, offset(dir, frame, radius, a0, 1), c, edge);
            put(b, pose, offset(dir, frame, radius, a1, 1), c, edge);
        }
    }

    /** A cloud wisp: an oval three times as long (east-west) as it is wide, white, soft at its rim. */
    private static void wisp(BufferBuilder b, Matrix4f pose, Vector3f dir, float radius, float alpha) {
        Vector3f[] frame = frame(dir);
        int n = 24;
        for (int s = 0; s < n; s++) {
            float a0 = s * Mth.TWO_PI / n, a1 = (s + 1) * Mth.TWO_PI / n;
            put(b, pose, dir, CLOUD, alpha);
            put(b, pose, offset(dir, frame, radius, a0, 3), CLOUD, 0);
            put(b, pose, offset(dir, frame, radius, a1, 3), CLOUD, 0);
        }
    }

    private static Vector3f[] frame(Vector3f dir) {
        Vector3f up = Math.abs(dir.y) > 0.99f ? new Vector3f(1, 0, 0) : new Vector3f(0, 1, 0);
        Vector3f across = new Vector3f(dir).cross(up).normalize();
        Vector3f along = new Vector3f(across).cross(dir).normalize();
        return new Vector3f[]{across, along};
    }

    private static Vector3f offset(Vector3f dir, Vector3f[] frame, float radius, float angle, float stretch) {
        float r = (float) Math.tan(radius);
        return new Vector3f(dir)
                .add(new Vector3f(frame[0]).mul(Mth.cos(angle) * r * stretch))
                .add(new Vector3f(frame[1]).mul(Mth.sin(angle) * r))
                .normalize();
    }

    private static Vector3f direction(float elevation, float bearing) {
        float flat = Mth.cos(elevation);
        return new Vector3f(flat * Mth.cos(bearing), Mth.sin(elevation), flat * Mth.sin(bearing));
    }

    private static void put(BufferBuilder b, Matrix4f pose, Vector3f d, float[] c, float alpha) {
        b.addVertex(pose, d.x * RADIUS, d.y * RADIUS, d.z * RADIUS).setColor(c[0], c[1], c[2], alpha);
    }

    private static void vertex(BufferBuilder builder, Matrix4f pose, float elevation, float bearing, float[] c, float alpha) {
        float flat = Mth.cos(elevation) * RADIUS;
        builder.addVertex(pose, flat * Mth.cos(bearing), Mth.sin(elevation) * RADIUS, flat * Mth.sin(bearing))
                .setColor(c[0], c[1], c[2], alpha);
    }

    private static float frac(float v) {
        return v - Mth.floor(v);
    }

    private static float[] rgb(int hex) {
        return new float[]{(hex >> 16 & 255) / 255f, (hex >> 8 & 255) / 255f, (hex & 255) / 255f};
    }
}
