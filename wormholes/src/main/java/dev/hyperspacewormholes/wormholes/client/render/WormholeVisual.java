package dev.hyperspacewormholes.wormholes.client.render;

import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.hyperspacewormholes.wormholes.ride.WormholeKind;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

public final class WormholeVisual {
    private static final float[] RING_COLOUR = {1.00f, 0.78f, 0.25f};
    private static final float[] HALO_COLOUR = {1.00f, 0.78f * 0.85f, 0.25f * 0.6f};
    private static final int PROFILE = 16;
    private static final int SPECKS = 8;
    private static final int BANDS = 4;

    public static void draw(MultiBufferSource buffers, Matrix4f pose, Quaternionf facing, Quaternionf cameraRotation,
                            float time, float radius, int rings, WormholeKind type, boolean rainbow, float alpha) {
        float[] colour = type.getColour();
        if (rainbow) colour = getRainbowColour(time, 0);
        float[] bright = Draw.whiten(colour, 0.45f);
        Matrix4f facingPose = new Matrix4f(pose).rotate(facing);
        Funnel funnel = new Funnel(radius);

        VertexConsumer glow = buffers.getBuffer(WarpRenderTypes.additive(WarpTextures.GLOW));
        Draw.addSquare(glow, facingPose, 0, 0, 0, funnel.outer * 1.3f, colour, 0.3f * alpha);
        Quaternionf facingBack = new Quaternionf(facing).conjugate();
        Matrix4f throat = new Matrix4f(facingPose).translate(0, 0, -funnel.depth).rotate(facingBack).rotate(cameraRotation);
        Draw.addSquare(glow, throat, 0, 0, 0, funnel.throat * 3.5f, colour, alpha);
        Draw.addSquare(glow, throat, 0, 0, 0, funnel.throat * 1.75f, bright, alpha);

        VertexConsumer walls = buffers.getBuffer(WarpRenderTypes.additive(WarpTextures.FUNNEL));
        drawFunnel(walls, facingPose, funnel, time, colour, rainbow, alpha);
        VertexConsumer stars = buffers.getBuffer(WarpRenderTypes.additive(WarpTextures.STAR));
        drawSpecks(stars, facingPose, funnel, time, radius * 0.11f, bright, alpha);
        drawRings(buffers, facingPose, funnel.outer, rings, alpha);
    }

    private static void drawSpecks(VertexConsumer out, Matrix4f pose, Funnel funnel, float time, float half,
                                   float[] colour, float alpha) {
        float steppedTime = Mth.floor(time / 2) * 2;
        for (int i = 0; i < SPECKS; i++) {
            float phase = (steppedTime * 0.012f + i / (float) SPECKS) % 1f;
            float angle = i * Mth.TWO_PI / SPECKS + phase * 5f;
            float distance = funnel.getRadius(phase * (PROFILE - 1));
            float x = Mth.cos(angle) * distance;
            float y = Mth.sin(angle) * distance;
            float light = Math.min(1f, phase * 8f) * (1 - phase * 0.6f);
            Draw.addSquare(out, pose, x, y, -funnel.getDepth(distance), half, colour, alpha * light);
        }
    }

    public static void drawRings(MultiBufferSource buffers, Matrix4f pose, Quaternionf facing, float radius, int rings,
                                 float alpha) {
        drawRings(buffers, new Matrix4f(pose).rotate(facing), new Funnel(radius).outer, rings, alpha);
    }

    private static void drawRings(MultiBufferSource buffers, Matrix4f pose, float outer, int rings, float alpha) {
        for (int i = 0; i < rings; i++) {
            float z = outer * 0.06f * (i + 1);
            float radius = outer * (1.05f + 0.16f * i);
            drawRing(buffers, pose, z, radius, WarpTextures.THIN_RING, WarpTextures.THIN_RING_GLOW, alpha);
        }
    }

    public static void drawGoldRing(MultiBufferSource buffers, Matrix4f pose, float radius, float alpha) {
        drawRing(buffers, pose, 0, radius, WarpTextures.RING, WarpTextures.RING_GLOW, alpha);
    }

    private static void drawRing(MultiBufferSource buffers, Matrix4f pose, float z, float radius, ResourceLocation ring,
                                 ResourceLocation halo, float alpha) {
        float half = radius / WarpTextures.RING_RADIUS;
        Draw.addSquare(buffers.getBuffer(WarpRenderTypes.additive(halo)), pose, 0, 0, z, half, HALO_COLOUR, 0.75f * alpha);
        Draw.addSquare(buffers.getBuffer(WarpRenderTypes.additive(ring)), pose, 0, 0, z, half, RING_COLOUR, alpha);
    }

    static float[] getRainbowColour(float time, float offset) {
        return Draw.toRgb(Mth.hsvToRgb((time * 0.01f + offset) % 1f, 0.75f, 1f));
    }

    private static void drawFunnel(VertexConsumer out, Matrix4f pose, Funnel funnel, float time, float[] own, boolean rainbow,
                                   float alpha) {
        int frame = Math.floorMod(Mth.floor(time / 3), WarpTextures.FUNNEL_FRAMES);
        int segments = WarpTextures.FUNNEL_SEGMENTS;
        float[] shaded = new float[3];
        for (int step = 0; step < PROFILE - 1; step++) {
            float r0 = funnel.getRadius(step);
            float r1 = funnel.getRadius(step + 1);
            float z0 = -funnel.getDepth(r0);
            float z1 = -funnel.getDepth(r1);
            float[] colour = own;
            if (rainbow) colour = getRainbowColour(time, step / (float) (PROFILE - 1));
            shadeBand(colour, Math.min(BANDS - 1, step * BANDS / (PROFILE - 1)), shaded);
            float light = alpha;
            if (step == 0) light *= 0.35f;
            else if (step == 1) light *= 0.7f;

            for (int i = 0; i < segments; i++) {
                float from = i * Mth.TWO_PI / segments;
                float to = (i + 1) * Mth.TWO_PI / segments;
                addVertex(out, pose, funnel, from, r0, z0, frame, shaded, light);
                addVertex(out, pose, funnel, to, r0, z0, frame, shaded, light);
                addVertex(out, pose, funnel, to, r1, z1, frame, shaded, light);
                addVertex(out, pose, funnel, from, r1, z1, frame, shaded, light);
            }
        }
    }

    private static void shadeBand(float[] colour, int band, float[] shaded) {
        float shade = 0.55f + 0.45f * band / (BANDS - 1);
        float white = band == BANDS - 1 ? 0.35f : 0f;
        for (int i = 0; i < 3; i++) {
            shaded[i] = Mth.lerp(white, colour[i] * shade, 1f);
        }
    }

    private static void addVertex(VertexConsumer out, Matrix4f pose, Funnel funnel, float angle, float radius, float z, int frame,
                                  float[] colour, float alpha) {
        float x = Mth.cos(angle) * radius;
        float y = Mth.sin(angle) * radius;
        float u = 0.5f + x / (2 * funnel.outer);
        float frameHeight = 1f / WarpTextures.FUNNEL_FRAMES;
        float v = (float) frame / WarpTextures.FUNNEL_FRAMES + (0.5f - y / (2 * funnel.outer)) * frameHeight;
        Draw.addVertex(out, pose, x, y, z, u, v, colour, alpha);
    }

    private static final class Funnel {
        final float outer;
        final float throat;
        final float depth;

        Funnel(float radius) {
            outer = radius * 1.7f;
            throat = outer * WarpTextures.FUNNEL_THROAT;
            depth = radius * 1.8f;
        }

        float getRadius(float step) {
            return outer * (float) Math.pow(throat / outer, step / (PROFILE - 1));
        }

        float getDepth(float radius) {
            float straight = (outer - radius) / (outer - throat);
            float plunging = (1 / radius - 1 / outer) / (1 / throat - 1 / outer);
            return depth * (0.5f * straight + 0.5f * plunging);
        }
    }
}
