package dev.hyperspacewormholes.wormholes.client.cinematic;

import static dev.hyperspacewormholes.wormholes.client.cinematic.Fx.*;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.hyperspacewormholes.wormholes.client.render.*;
import java.util.*;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.*;
import net.minecraft.world.phys.Vec3;

// The big numbers in here are all frames of the scene in Ultra Sun, at 30 a second
final class PowerUpEffects {
    private record Bokeh(float x, float y, float z, float from, float lasts, float speed, float[] rgb, float size) {}
    private record Ray(float angle, float length, float width, float turn) {}
    private record Stream(float angle, float height, float speed, float radius, float width) {}
    private record Sparkle(float x, float y, float z, float from, float lasts) {}
    private record Cue(int frame, String sound, float volume) {}

    static final int AURA_FRAME = 266;
    private static final int[] BOKEH_COLOURS = {0xFF58C8, 0x9CFF6A, 0xFFE45A, 0xFF9A3C, 0x8CF4FF, 0xFFFFFF};
    private static final int[] WHEEL_COLOURS = {0xFF4FA0, 0xFF8A2E, 0xFFE040, 0xC24FFF, 0xFF4F6A, 0xFFC040};
    private static final List<Cue> CUES = List.of(
            new Cue(222, "c03a5", 1),
            new Cue(239, "c0396", 1),
            new Cue(269, "c03b6", 1),
            new Cue(279, "c03e1", 1),
            new Cue(284, "c0278.28fc6770", 0.4724f),
            new Cue(295, "c0277.2a1d088b", 0.5512f));
    private static final int STAR_DOTS = 48;
    private static final List<Bokeh> BOKEH = new ArrayList<>();
    private static final List<Ray> RAYS = new ArrayList<>();
    private static final List<Stream> STREAMS = new ArrayList<>();
    private static final List<Sparkle> SPARKLES = new ArrayList<>();
    private static float size = 1;
    private static int nextCue;

    static {
        // The seed never changes, so moving any of these around changes how the whole scene looks
        RandomSource random = RandomSource.create(1221);
        for (int i = 0; i < 46; i++) BOKEH.add(createBokeh(random));
        for (int i = 0; i < 40; i++) RAYS.add(createRay(random, Mth.TWO_PI * i / 40));
        for (int i = 0; i < 10; i++) STREAMS.add(createStream(random));
        for (int i = 0; i < 40; i++) SPARKLES.add(createSparkle(random));
    }

    private static Bokeh createBokeh(RandomSource random) {
        double angle = random.nextDouble() * Mth.TWO_PI;
        float[] rgb = Draw.toRgb(BOKEH_COLOURS[random.nextInt(BOKEH_COLOURS.length)]);
        float height = (float) (random.nextDouble() * 1.4 - 0.4);
        float from = 215 + random.nextFloat() * 38;
        float lasts = 14 + random.nextFloat() * 16;
        float speed = 0.25f + random.nextFloat() * 0.55f;
        return new Bokeh((float) Math.cos(angle), height, (float) Math.sin(angle), from, lasts, speed, rgb,
                2 + random.nextFloat() * 5);
    }

    private static Ray createRay(RandomSource random, float evenAngle) {
        float angle = (float) (evenAngle + random.nextDouble() * 0.12);
        float length = 0.6f + random.nextFloat() * 0.8f;
        float width = 0.04f + random.nextFloat() * 0.08f;
        return new Ray(angle, length, width, random.nextFloat() * 6);
    }

    private static Stream createStream(RandomSource random) {
        float angle = random.nextFloat() * Mth.TWO_PI;
        float height = (random.nextFloat() - 0.5f) * 1.2f;
        float speed = 0.05f + random.nextFloat() * 0.05f;
        float radius = 0.7f + random.nextFloat() * 0.6f;
        return new Stream(angle, height, speed, radius, random.nextFloat() * 0.8f + 0.2f);
    }

    private static Sparkle createSparkle(RandomSource random) {
        float x = (float) random.nextGaussian();
        float y = (float) random.nextGaussian();
        float z = (float) random.nextGaussian();
        float from = 269 + random.nextFloat() * 120;
        return new Sparkle(x, y, z, from, 10 + random.nextFloat() * 14);
    }

    static void start(float sizeFactor) {
        size = sizeFactor;
        nextCue = 0;
    }

    static Vec3 getShake(double frame) {
        double strength = 0;
        if (frame >= 220 && frame < 260) strength = 0.06 * (1 - ramp(frame, 240, 260));
        if (frame >= 280 && frame < 350) strength = 0.16 * (1 - ramp(frame, 300, 350));

        double x = Math.sin(frame * 2.1) * strength;
        double y = Math.sin(frame * 2.9 + 1) * strength * 0.7;
        double z = Math.cos(frame * 2.4) * strength;
        return new Vec3(x, y, z).scale(size);
    }

    static void tick(double frame) {
        while (nextCue < CUES.size() && frame >= CUES.get(nextCue).frame) {
            Cue cue = CUES.get(nextCue);
            playSound("usum.se." + cue.sound, SoundSource.NEUTRAL, cue.volume);
            nextCue++;
        }
    }

    static void draw(WorldRenderContext context, Vec3 body, double frame) {
        GlowQuads quads = new GlowQuads(context);
        Vec3 chest = body.add(0, 1.6 * size, 0);
        drawHeat(quads, chest, frame);
        drawBokeh(quads, chest, frame);
        drawStreaks(quads, chest, frame);
        drawBurst(quads, chest, frame);

        float swirl = fade(frame, 282, 300, 395, 409);
        if (swirl > 0) {
            drawStreams(quads, body, frame, swirl);
            drawSparkles(quads, body, frame);
        }
        quads.draw();
    }

    private static void drawHeat(GlowQuads quads, Vec3 chest, double frame) {
        float heat = fade(frame, 205, 250, 262, 272);
        if (heat <= 0) return;
        drawGlow(quads, chest, 4.5 * size, 1f, 0.98f, 0.9f, 0.55f * heat);
        drawGlow(quads, chest, 9 * size, 1f, 0.9f, 0.7f, 0.25f * heat);
    }

    private static void drawBokeh(GlowQuads quads, Vec3 chest, double frame) {
        for (Bokeh bokeh : BOKEH) {
            double life = (frame - bokeh.from) / bokeh.lasts;
            if (life < 0 || life > 1) continue;
            double distance = (1.5 + life * 9 * bokeh.speed) * size;
            double height = (bokeh.y * 3 + life * 2) * size;
            Vec3 pos = chest.add(bokeh.x * distance, height, bokeh.z * distance);
            float alpha = (float) Math.sin(life * Math.PI) * 0.8f;
            drawGlow(quads, pos, bokeh.size * 0.09 * size, bokeh.rgb[0], bokeh.rgb[1], bokeh.rgb[2], alpha);
        }
    }

    private static void drawStreaks(GlowQuads quads, Vec3 chest, double frame) {
        float alpha = 0.6f * fade(frame, 222, 236, 255, 266);
        if (alpha <= 0) return;
        for (Ray ray : RAYS) {
            Vec3 direction = quads.toScreenPlane(Math.cos(ray.angle), Math.sin(ray.angle));
            Vec3 from = chest.add(direction.scale(2 * size));
            Vec3 to = chest.add(direction.scale((7 + ray.length * 8) * size));
            quads.addRay(from, to, ray.width * 3 * size, 1f, 0.86f, 0.35f, alpha);
        }
    }

    private static void drawBurst(GlowQuads quads, Vec3 chest, double frame) {
        float burst = fade(frame, 275, 278, 296, 312);
        if (burst <= 0) return;
        double growth = 0.3 + 0.7 * smooth(frame, 275, 296);
        for (Ray ray : RAYS) {
            double angle = ray.angle + ray.turn * 0.02;
            double length = (8 + ray.length * 22) * growth * size;
            Vec3 tip = chest.add(quads.toScreenPlane(Math.cos(angle), Math.sin(angle)).scale(length));
            quads.addRay(chest, tip, ray.width * 4 * size, 0.9f, 1f, 0.92f, 0.85f * burst);
        }
        drawGlow(quads, chest, 7 * size, 0.6f, 1f, 0.85f, 0.6f * burst);
    }

    private static void drawStreams(GlowQuads quads, Vec3 body, double frame, float swirl) {
        Vec3[] trail = new Vec3[14];
        for (Stream stream : STREAMS) {
            int turn = stream.height > 0 ? 1 : -1;
            double distance = (3.2 + 1.4 * stream.radius) * size;
            for (int i = 0; i < trail.length; i++) {
                double then = frame - i * 1.3;
                double angle = stream.angle + then * stream.speed * turn;
                double height = (stream.height * 3 + Math.sin(then * 0.05 + stream.angle) * 1.5) * size;
                trail[i] = body.add(Math.cos(angle) * distance, 1.5 * size + height, Math.sin(angle) * distance);
            }
            quads.addRibbon(trail, 0.35 * stream.width * size, false, 1f, 0.84f, 0.36f, 0.55f * swirl);
        }
    }

    private static void drawSparkles(GlowQuads quads, Vec3 body, double frame) {
        for (Sparkle sparkle : SPARKLES) {
            double life = (frame - sparkle.from) / sparkle.lasts;
            if (life < 0 || life > 1) continue;
            double height = (1.5 + sparkle.y * 2.5 + life) * size;
            Vec3 pos = body.add(sparkle.x * 3.5 * size, height, sparkle.z * 3.5 * size);
            drawGlow(quads, pos, 0.18 * size, 1f, 0.95f, 0.6f, (float) Math.sin(life * Math.PI));
        }
    }

    private static void drawGlow(GlowQuads quads, Vec3 pos, double size, float r, float g, float b, float alpha) {
        if (alpha > 0.002f) quads.addSprite(pos, size, r, g, b, alpha);
    }

    static void drawScreen(GuiGraphics g, double frame) {
        tintScreen(g, 1 - ramp(frame, 0, 8), 0x000000);
        tintScreen(g, 0.25f * fade(frame, 181, 190, 200, 206), 0x000000);
        tintScreen(g, 0.18f * fade(frame, 220, 222, 224, 230) + 0.22f * fade(frame, 237, 239, 241, 248), 0xFFF4D0);

        drawColourWheel(g, frame);
        tintScreen(g, 0.9f * fade(frame, 246, 252, 256, 262), 0xFFF6B8);
        drawStar(g, fade(frame, 265, 266, 269, 270));
        drawFlashes(g, frame);
        tintScreen(g, ramp(frame, 401, 409), 0x000000);
    }

    private static void drawColourWheel(GuiGraphics g, double frame) {
        float alpha = 0.7f * fade(frame, 254, 258, 264, 268);
        int height = g.guiHeight();
        for (int i = 0; i < WHEEL_COLOURS.length; i++) {
            double angle = Mth.TWO_PI * i / WHEEL_COLOURS.length + frame * 0.05;
            int x = g.guiWidth() / 2 + (int) (Math.cos(angle) * height * 0.45);
            int y = height / 2 + (int) (Math.sin(angle) * height * 0.45);
            drawGlow(g, x, y, height * 0.7f, WHEEL_COLOURS[i], alpha);
        }
    }

    private static void drawStar(GuiGraphics g, float alpha) {
        tintScreen(g, 0.92f * alpha, 0x05060A);
        if (alpha > 0) {
            drawStarArm(g, 1, 1, alpha);
            drawStarArm(g, -1, 1, alpha);
            drawStarArm(g, 1, -1, alpha);
            drawStarArm(g, -1, -1, alpha);
        }
        drawGlow(g, g.guiWidth() / 2, g.guiHeight() / 2, g.guiHeight() * 0.25f, 0xFFFFFF, alpha);
    }

    private static void drawStarArm(GuiGraphics g, int dx, int dy, float alpha) {
        int width = g.guiWidth();
        int height = g.guiHeight();
        for (int i = 0; i < STAR_DOTS; i++) {
            float along = i / (float) STAR_DOTS;
            int x = width / 2 + (int) (dx * along * width * 0.42);
            int y = height / 2 + (int) (dy * along * width * 0.24);
            int half = Math.max(1, (int) ((1 - along) * height * 0.012));
            g.fill(x - half, y - half, x + half, y + half, toArgb(alpha * (1 - along), 0xFFF8E8));
        }
    }

    private static void drawFlashes(GuiGraphics g, double frame) {
        int x = g.guiWidth() / 2;
        int y = g.guiHeight() / 2;
        int height = g.guiHeight();

        float teal = fade(frame, 268, 269, 271, 273);
        tintScreen(g, 0.85f * teal, 0x0E3A36);
        drawGlow(g, x, y, (float) (height * (0.15 + 0.35 * ramp(frame, 268, 273))), 0xEAFFFF, teal);

        float cyan = fade(frame, 271, 272, 276, 278);
        tintScreen(g, 0.85f * cyan, 0x1EB8F0);
        drawGlow(g, x, y, height * 0.75f, 0xFFF080, cyan);
        drawGlow(g, x, y, height * 0.42f, 0xFFFDE0, cyan);

        tintScreen(g, 0.35f * fade(frame, 276, 277, 282, 292), 0xC8FFE8);
    }

    private static void drawGlow(GuiGraphics g, int x, int y, float size, int colour, float alpha) {
        if (alpha <= 0.002f) return;
        int width = Math.max(2, (int) size);
        float[] rgb = Draw.toRgb(colour);
        RenderSystem.enableBlend();
        g.setColor(rgb[0], rgb[1], rgb[2], Mth.clamp(alpha, 0, 1));
        g.blit(WarpTextures.GLOW, x - width / 2, y - width / 2, width, width, 0, 0, 16, 16, 16, 16);
        g.setColor(1f, 1f, 1f, 1f);
        RenderSystem.disableBlend();
    }
}
