package dev.hyperspacewormholes.wormholes.client.render;

import com.mojang.blaze3d.vertex.*;
import dev.hyperspacewormholes.wormholes.client.render.RideOpeningRenderer.Fade;
import java.util.Random;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

final class OpeningLights {
    // at and length are shares of the corridor counted from the mouth
    private record Ray(int column, int width, float wallShare, float at, float length, float light, float[] colour) {}
    private record Streak(float angle, float distance, float at, float length, float[] colour) {}

    private static final Fade WEBS_IN = new Fade(94, 106);
    private static final Fade WEBS_OUT = new Fade(128, 142);
    private static final Fade RING_IN = new Fade(122, 128);
    private static final Fade RING_OUT = new Fade(142, 150);
    private static final Fade EDGE_IN = new Fade(160, 167);
    private static final Fade STREAKS_IN = new Fade(30, 60);
    private static final Fade STREAKS_OUT = new Fade(172, 184);
    private static final Fade STREAKS_SPEED_UP = new Fade(84, 118);
    private static final float SPEED_UP_FROM = 84;
    private static final float SPEED_UP_FRAMES = 40;
    private static final float EXTRA_SPEED = 330;
    private static final float STREAK_SPEED = 190;
    private static final float STREAK_SPAN = 9000;
    private static final float STREAK_WIDTH = 12;
    private static final float WALL_SHARE = RideOpeningRenderer.WALL_SHARE;
    private static final float[] PALE = RideOpeningRenderer.PALE;
    private static final float[] PINK = {1f, 0.90f, 1f};
    private static final float[] CYAN = {0.35f, 0.95f, 1f};
    private static final float[][] COLOURS = {
            {0.25f, 1f, 0.45f}, {1f, 0.35f, 0.5f}, CYAN, {1f, 0.45f, 0.95f}, {0.4f, 0.5f, 1f}};
    private static final float[] LINE_LIGHT = new float[24];
    private static final Ray[] RAYS = new Ray[150];
    private static final Streak[] STREAKS = new Streak[46];

    static {
        // One more roll anywhere would move everything after it. The widths have their own to stay out of that
        Random random = new Random(4417);
        Random widths = new Random(91);
        for (int i = 0; i < LINE_LIGHT.length; i++) LINE_LIGHT[i] = 0.35f + random.nextInt(4) * 0.2f;
        for (int i = 0; i < RAYS.length; i++) RAYS[i] = createRay(random, widths, i % 9 == 0);
        for (int i = 0; i < STREAKS.length; i++) STREAKS[i] = createStreak(random);
    }

    private final RideOpeningRenderer corridor;
    private final OpeningCone cone;
    private final float frame;
    private final float eyeZ;

    OpeningLights(RideOpeningRenderer corridor) {
        this.corridor = corridor;
        cone = corridor.cone;
        frame = corridor.frame;
        eyeZ = corridor.eyeZ;
    }

    private static Ray createRay(Random random, Random widths, boolean isWide) {
        int column = random.nextInt(OpeningCone.HALVES);
        float wallShare = WALL_SHARE;
        if (random.nextFloat() >= 0.6f) wallShare = 0.6f + random.nextFloat() * 0.35f;
        float at = 0.0012f * (float) Math.pow(400, random.nextFloat());
        float length = at * (0.4f + random.nextFloat() * 1.6f);
        float light = 0.12f + random.nextInt(4) * 0.11f;
        int width;
        if (isWide) {
            width = 4 + widths.nextInt(4);
            light = 0.15f;
        } else {
            width = 1 + widths.nextInt(2);
        }
        return new Ray(column, width, wallShare, at, length, light, getRayColour(random));
    }

    private static float[] getRayColour(Random random) {
        if (random.nextFloat() < 0.5f) return random.nextBoolean() ? PALE : PINK;
        if (random.nextFloat() < 0.6f) return Draw.whiten(CYAN, 0.15f);
        return Draw.whiten(COLOURS[random.nextInt(COLOURS.length)], 0.2f);
    }

    private static Streak createStreak(Random random) {
        float angle = random.nextFloat() * Mth.TWO_PI;
        float distance = 110f + random.nextFloat() * 320f;
        float at = random.nextFloat();
        float length = 120f + random.nextFloat() * 260f;
        return new Streak(angle, distance, at, length, COLOURS[random.nextInt(COLOURS.length)]);
    }

    void draw() {
        BufferBuilder out = TunnelRenderer.beginTextured(WarpTextures.STAR, true);
        float back = Math.max(corridor.behind, cone.mouth() + cone.length() * 1.4f);
        addLines(out, back);
        addWebs(out);
        if (corridor.rays > 0) addRays(out, back);
        addMouthLights(out);
        Draw.endQuads(out);
    }

    private void addLines(VertexConsumer out, float back) {
        float rays = corridor.rays;
        float mouth = cone.mouth();
        float middle = mouth - 0.45f * (mouth - eyeZ);
        float far = Mth.lerp(rays, 1f, 0.4f);
        float side = Mth.lerp(rays, 0.4f, 0.25f);
        for (int i = 0; i < LINE_LIGHT.length; i++) {
            int half = i * OpeningCone.COLUMNS / LINE_LIGHT.length * 2;
            float light = Mth.lerp(rays, 0.36f, 0.6f * LINE_LIGHT[i]);
            cone.addStrip(out, half, back, middle, WALL_SHARE, PALE, light);
            cone.addStrip(out, half, middle, mouth, WALL_SHARE, PALE, light * far);
            cone.addStrip(out, half + 1, back, middle, WALL_SHARE, PALE, light * side);
            cone.addStrip(out, half + 1, middle, mouth, WALL_SHARE, PALE, light * side * far);
        }
    }

    private void addWebs(VertexConsumer out) {
        float alpha = 0.22f * WEBS_IN.at(frame) * (1 - WEBS_OUT.at(frame));
        for (int i = 0; i < 4; i++) {
            float at = 0.014f + i * 0.026f + (i % 2) * 0.006f;
            cone.addRing(out, cone.getZ(at + 0.0015f), cone.getZ(at), WALL_SHARE, PALE, alpha);
        }
    }

    private void addRays(VertexConsumer out, float back) {
        float backShare = (back - cone.mouth()) / cone.length();
        for (Ray ray : RAYS) {
            if (ray.at > backShare) continue;
            float z0 = cone.getZ(ray.at);
            float z1 = cone.getZ(Math.min(ray.at + ray.length, backShare));
            float dimFrom = Mth.lerp(0.4f, z0, z1);
            float nearEye = Mth.clamp((z1 - eyeZ) / (corridor.eyeRadius * 2f) + 1f, 0.3f, 1f);
            float alpha = corridor.rays * ray.light * nearEye;
            for (int half = ray.column; half < ray.column + ray.width; half++) {
                cone.addStrip(out, half % OpeningCone.HALVES, z1, dimFrom, ray.wallShare, ray.colour, alpha);
                cone.addStrip(out, half % OpeningCone.HALVES, dimFrom, z0, ray.wallShare, ray.colour, alpha * 0.6f);
            }
            if (ray.wallShare < 0.95f) {
                cone.addFin(out, ray.column, z1, dimFrom, ray.wallShare, ray.colour, alpha);
                cone.addFin(out, ray.column, dimFrom, z0, ray.wallShare, ray.colour, alpha * 0.6f);
            }
        }
    }

    private void addMouthLights(VertexConsumer out) {
        float mouth = cone.mouth();
        float radius = cone.mouthRadius();
        float near = corridor.near;
        float drifting = RING_IN.at(frame) * (1 - RING_OUT.at(frame));
        float at = 0.071f + (frame - 132f) * 0.0008f;
        cone.addRing(out, cone.getZ(at + 0.0035f), cone.getZ(at), WALL_SHARE, PALE, 0.22f * drifting);
        float edge = 0.3f * EDGE_IN.at(frame);
        cone.addRing(out, cone.getZ(0.0204f), cone.getZ(0.0185f), WALL_SHARE, PINK, edge);

        float pink = Mth.lerp(near, 0.1f, 0.2f);
        for (int i = 0; i < 4; i++) {
            float z0 = mouth - (1f - i * 0.25f) * radius;
            float z1 = mouth - (0.75f - i * 0.25f) * radius;
            cone.addRing(out, z0, z1, WALL_SHARE, PINK, pink * (i + 1) / 4f);
        }
        cone.addRing(out, mouth - 0.1f * radius, mouth - 0.04f * radius, WALL_SHARE, Draw.WHITE, 0.25f * near);
        cone.addRing(out, mouth - 0.04f * radius, mouth + 0.06f * radius, WALL_SHARE, Draw.WHITE, 0.45f * near);
    }

    void drawStreaks() {
        float shown = STREAKS_IN.at(frame) * (1 - STREAKS_OUT.at(frame));
        if (shown <= 0) return;
        float fast = STREAKS_SPEED_UP.at(frame);
        BufferBuilder out = TunnelRenderer.beginTextured(WarpTextures.STAR, true);
        for (int i = 0; i < STREAKS.length; i++) addStreak(out, i, fast, 0f, 0f, shown);
        for (int i = 0; i < STREAKS.length; i++) addStreak(out, i, fast, 0.37f, 2.4f, shown * fast);
        Draw.endQuads(out);
    }

    private void addStreak(VertexConsumer out, int i, float fast, float shift, float turn, float shown) {
        Streak streak = STREAKS[i];
        float speed = 0.8f + 0.4f * STREAKS[(i * 7) % STREAKS.length].at;
        float travel = frame * STREAK_SPEED + getExtraTravel(frame);
        float run = (streak.at + shift) * STREAK_SPAN - travel * speed;
        float z = eyeZ + run - Mth.floor(run / STREAK_SPAN) * STREAK_SPAN;
        float length = streak.length * Mth.lerp(fast, 1f, 3.2f);

        float fromEye = Mth.clamp((z - eyeZ) / Mth.lerp(fast, 500f, 1500f), 0f, 1f);
        float fromEnd = Mth.clamp((eyeZ + STREAK_SPAN - z) / 2500f, 0f, 1f);
        float fromMouth = Mth.clamp((cone.mouth() - z - length) / 1500f, 0f, 1f);
        float alpha = shown * fromEye * fromEnd * fromMouth;
        if (alpha < 0.01f) return;

        float distance = streak.distance * Mth.lerp(fast, 1f, 2.1f);
        float half = STREAK_WIDTH * Mth.lerp(fast, 1f, 0.6f);
        float x = Mth.cos(streak.angle + turn) * distance;
        float y = Mth.sin(streak.angle + turn) * distance;
        Matrix4f pose = cone.pose();
        for (int part = 0; part < 3; part++) {
            float z0 = z + length * part / 3f;
            float z1 = z + length * (part + 1) / 3f;
            float light = alpha * (0.7f - part * 0.23f);
            OpeningCone.addEdge(out, pose, x - half, y, x + half, y, z0, streak.colour, light);
            OpeningCone.addEdge(out, pose, x + half, y, x - half, y, z1, streak.colour, light);
            OpeningCone.addEdge(out, pose, x, y - half, x, y + half, z0, streak.colour, light);
            OpeningCone.addEdge(out, pose, x, y + half, x, y - half, z1, streak.colour, light);
        }
    }

    static float getExtraTravel(float frame) {
        float since = Math.max(0f, frame - SPEED_UP_FROM);
        if (since < SPEED_UP_FRAMES) return EXTRA_SPEED * since * since / (2 * SPEED_UP_FRAMES);
        return EXTRA_SPEED * (since - SPEED_UP_FRAMES / 2);
    }
}
