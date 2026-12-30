package dev.hyperspacewormholes.wormholes.client.render;

import com.mojang.blaze3d.vertex.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

// A round piece of tunnel lying along z. slope is how much its radius grows over its whole length. What's drawn on it
// is a share of the radius from the middle, and 1 is right on the wall
record OpeningCone(Matrix4f pose, float mouth, float length, float mouthRadius, float slope) {
    // How a texture goes around the cone. turn is in columns of pixels
    record Wrap(float share, int turn, float vShift, float vWraps) {}

    static final int COLUMNS = 192;
    static final int ROWS = 192;
    static final int HALVES = COLUMNS * 2;
    private static final int SIDES = 144;
    private static final float TAPER = 1.16f;
    private static final float FIN_DEPTH = 2f / COLUMNS;
    private static final float[] SIDE_COS = Draw.buildTable(SIDES + 1, i -> Mth.cos(i * Mth.TWO_PI / SIDES));
    private static final float[] SIDE_SIN = Draw.buildTable(SIDES + 1, i -> Mth.sin(i * Mth.TWO_PI / SIDES));
    private static final float[] HALF_COS = Draw.buildTable(HALVES + 1, i -> Mth.cos(i * Mth.TWO_PI / HALVES));
    private static final float[] HALF_SIN = Draw.buildTable(HALVES + 1, i -> Mth.sin(i * Mth.TWO_PI / HALVES));

    static float snapToPixel(float shift) {
        return Mth.floor(shift * ROWS) / (float) ROWS;
    }

    float getRadius(float z) {
        return mouthRadius + slope * (z - mouth) / length;
    }

    float getZ(float share) {
        return mouth + length * share;
    }

    float getRow(float z, float vShift, float vWraps) {
        return ((z - mouth) / length + vShift) * vWraps;
    }

    void drawLayer(ResourceLocation texture, boolean additive, float z0, float z1, float share, float vShift,
                   float[] rgb, float alpha) {
        BufferBuilder out = TunnelRenderer.beginTextured(texture, additive);
        addPixels(out, z0, z1, new Wrap(share, 0, vShift, 1f), rgb, alpha);
        Draw.endQuads(out);
    }

    void addPixels(VertexConsumer out, float z0, float z1, Wrap wrap, float[] rgb, float alpha) {
        if (alpha <= 0.004f || z0 == z1) return;
        float first = getRadius(z0);
        float last = getRadius(z1);
        float uShift = (float) wrap.turn / COLUMNS;
        int pieces = Math.max(1, Mth.ceil(Math.abs(Math.log(first / last)) / Math.log(TAPER)));
        float from = z0;
        for (int i = 1; i <= pieces; i++) {
            float radius = first * (float) Math.pow(last / first, (float) i / pieces);
            float to = z1;
            if (i < pieces) to = z0 + (z1 - z0) * (radius - first) / (last - first);
            float v0 = getRow(from, wrap.vShift, wrap.vWraps);
            float v1 = getRow(to, wrap.vShift, wrap.vWraps);
            addPiece(out, from, to, wrap.share, 1f, uShift, v0, v1, rgb, alpha);
            from = to;
        }
    }

    void addPiece(VertexConsumer out, float z0, float z1, float share, float uWraps, float uShift, float v0, float v1,
                  float[] rgb, float alpha) {
        float r0 = getRadius(z0) * share;
        float r1 = getRadius(z1) * share;
        for (int i = 0; i < SIDES; i++) {
            float u0 = uWraps * i / SIDES + uShift;
            float u1 = uWraps * (i + 1) / SIDES + uShift;
            Draw.addVertex(out, pose, SIDE_COS[i] * r0, SIDE_SIN[i] * r0, z0, u0, v0, rgb, alpha);
            Draw.addVertex(out, pose, SIDE_COS[i + 1] * r0, SIDE_SIN[i + 1] * r0, z0, u1, v0, rgb, alpha);
            Draw.addVertex(out, pose, SIDE_COS[i + 1] * r1, SIDE_SIN[i + 1] * r1, z1, u1, v1, rgb, alpha);
            Draw.addVertex(out, pose, SIDE_COS[i] * r1, SIDE_SIN[i] * r1, z1, u0, v1, rgb, alpha);
        }
    }

    void addRing(VertexConsumer out, float z0, float z1, float share, float[] rgb, float alpha) {
        if (alpha > 0.004f) addPiece(out, z0, z1, share, 0f, 0.5f, 0.5f, 0.5f, rgb, alpha);
    }

    void addStrip(VertexConsumer out, int half, float z0, float z1, float share, float[] rgb, float alpha) {
        if (alpha <= 0.004f) return;
        float r0 = getRadius(z0) * share;
        float r1 = getRadius(z1) * share;
        float x0 = HALF_COS[half];
        float y0 = HALF_SIN[half];
        float x1 = HALF_COS[half + 1];
        float y1 = HALF_SIN[half + 1];
        addEdge(out, pose, x0 * r0, y0 * r0, x1 * r0, y1 * r0, z0, rgb, alpha);
        addEdge(out, pose, x1 * r1, y1 * r1, x0 * r1, y0 * r1, z1, rgb, alpha);
    }

    void addFin(VertexConsumer out, int half, float z0, float z1, float share, float[] rgb, float alpha) {
        float x = (HALF_COS[half] + HALF_COS[half + 1]) / 2;
        float y = (HALF_SIN[half] + HALF_SIN[half + 1]) / 2;
        float in0 = getRadius(z0) * (share - FIN_DEPTH);
        float in1 = getRadius(z1) * (share - FIN_DEPTH);
        float out0 = getRadius(z0) * share;
        float out1 = getRadius(z1) * share;
        addEdge(out, pose, x * out0, y * out0, x * in0, y * in0, z0, rgb, alpha);
        addEdge(out, pose, x * in1, y * in1, x * out1, y * out1, z1, rgb, alpha);
    }

    void addDisc(VertexConsumer out, float z, float radius, float[] rgb, float alpha) {
        for (int i = 0; i < SIDES; i += 2) {
            Draw.addVertex(out, pose, 0, 0, z, 0.5f, 0.5f, rgb, alpha);
            for (int k = i; k <= i + 2; k++) {
                Draw.addVertex(out, pose, SIDE_COS[k] * radius, SIDE_SIN[k] * radius, z, 0.5f, 0.5f, rgb, alpha);
            }
        }
    }

    // Half of a plain quad, the other half goes the opposite way or it comes out twisted
    static void addEdge(VertexConsumer out, Matrix4f pose, float x0, float y0, float x1, float y1, float z,
                        float[] rgb, float alpha) {
        Draw.addVertex(out, pose, x0, y0, z, 0.5f, 0.5f, rgb, alpha);
        Draw.addVertex(out, pose, x1, y1, z, 0.5f, 0.5f, rgb, alpha);
    }
}
