package dev.hyperspacewormholes.wormholes.client.render;

import com.mojang.blaze3d.vertex.*;
import dev.hyperspacewormholes.wormholes.client.RideOpening;
import dev.hyperspacewormholes.wormholes.client.render.OpeningCone.Wrap;
import dev.hyperspacewormholes.wormholes.client.render.RideOpeningRenderer.Fade;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

// The smoky tunnel you can see through the mouth, covered in black until the hole opens
final class OpeningTail {
    private record Part(float z, float radius, float light) {}

    private static final Part[] PARTS = {
            new Part(0f, 781.5f, 0.95f),
            new Part(380f, 765f, 0.95f),
            new Part(760f, 743f, 0.9f),
            new Part(1150f, 692f, 0.7f),
            new Part(1534f, 640f, 0.45f),
            new Part(2010f, 535f, 0.25f),
            new Part(2491f, 430f, 0f)};
    private static final int LAST = PARTS.length - 1;
    static final float LENGTH = PARTS[LAST].z;
    private static final Fade OPENS = new Fade(RideOpening.HOLE_OPENS, 185);
    private static final Fade LIGHTS_UP = new Fade(166, 188);
    private static final int INNER_PARTS = 4;
    private static final float INNER_SHARE = 0.94f;
    private static final float INNER_SHIFT = 2.5f;
    private static final int INNER_START = OpeningCone.COLUMNS - 23;
    private static final float TURN_SPEED = 0.12f;
    private static final float INNER_TURN_SPEED = 0.18f;
    private static final float SMOKE_WRAPS = 0.19f;
    private static final float CLOUD_SHARE = 0.35f;
    private static final int COLOURED_PARTS = 3;
    private static final float[] BLACK = {0.01f, 0.01f, 0.03f};
    private static final float[] LIGHT = {0.44f, 0.49f, 0.66f};
    private static final float UNLIT = 0.26f;

    private final Matrix4f pose;
    private final float frame;
    private final float mouth;
    private final float size;
    private final float near;
    private final float[][] colours;

    OpeningTail(Matrix4f pose, float frame, float mouth, float size) {
        this.pose = pose;
        this.frame = frame;
        this.mouth = mouth;
        this.size = size;
        near = RideOpeningRenderer.MOUTH_GETS_NEAR.at(frame);
        colours = getColours(LIGHTS_UP.at(frame));
    }

    private static float[][] getColours(float lit) {
        float[][] colours = new float[LAST][3];
        for (int i = 0; i < LAST; i++) {
            float[] cloud = UltraTunnel.CLOUDS[1 - i % 2];
            for (int k = 0; k < 3; k++) {
                float light = Mth.lerp(lit, UNLIT, LIGHT[k]);
                colours[i][k] = Mth.lerp(CLOUD_SHARE, light, cloud[k]) * (1.3f - 0.14f * i);
            }
        }
        return colours;
    }

    void draw() {
        float open = OPENS.at(frame);
        if (open < 1) drawCover(1 - open);

        int turn = Mth.floor(frame * TURN_SPEED);
        int innerTurn = INNER_START - Mth.floor(frame * INNER_TURN_SPEED);
        BufferBuilder out = TunnelRenderer.beginTextured(WarpTextures.SMOKE, false);
        for (int i = LAST - 1; i >= 0; i--) addSmoke(out, i, 1f, turn, 0);
        for (int i = INNER_PARTS - 1; i >= 0; i--) addSmoke(out, i, INNER_SHARE, innerTurn, INNER_SHIFT);
        Draw.endQuads(out);
    }

    private void drawCover(float alpha) {
        BufferBuilder out = TunnelRenderer.beginTextured(WarpTextures.STAR, false);
        getCone(LAST - 1).addDisc(out, mouth + LENGTH, PARTS[LAST].radius * size, BLACK, alpha);
        for (int i = LAST - 1; i >= 0; i--) {
            float[] deep = BLACK;
            if (i < COLOURED_PARTS) deep = new float[]{colours[i][0] * 0.5f, colours[i][1] * 0.5f, colours[i][2] * 0.5f};
            getCone(i).addRing(out, mouth + PARTS[i + 1].z, mouth + PARTS[i].z, 1f, deep, alpha);
        }
        Draw.endQuads(out);
    }

    private void addSmoke(VertexConsumer out, int i, float share, int turn, float vShift) {
        float alpha = PARTS[i].light;
        if (i == 0) alpha *= near;
        float far = mouth + PARTS[i + 1].z;
        Wrap wrap = new Wrap(share, turn, i + vShift, SMOKE_WRAPS);
        getCone(i).addPixels(out, far, mouth + PARTS[i].z, wrap, colours[i], alpha);
    }

    private OpeningCone getCone(int i) {
        Part from = PARTS[i];
        Part to = PARTS[i + 1];
        return new OpeningCone(pose, mouth + from.z, to.z - from.z, from.radius * size, (to.radius - from.radius) * size);
    }
}
