package dev.hyperspacewormholes.wormholes.client.cinematic;

import static dev.hyperspacewormholes.wormholes.client.cinematic.Fx.*;

import dev.hyperspacewormholes.wormholes.client.render.Draw;
import java.util.*;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.*;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

// The big numbers in here are all frames of the scene, at 30 a second like the game has it
final class UltraBurstEffects {
    private record Streak(Vec3 axis, float angle, float speed, float radius, float from, float lasts) {}
    private record Shard(Vec3 direction, float speed, float from, float lasts, float size, float[] rgb) {}

    private static final int REVEALED = 370;
    private static final int STREAK_COUNT = 18, SHARD_COUNT = 70;
    private static final int BURST_RAYS = 30;
    private static final int DOME_SEGMENTS = 40;
    private static final int DOME_RINGS = 14;
    private static final int[] SHARD_COLOURS = {0xFF6FD8, 0x6FF2FF, 0x9CFF7A, 0xFFF06A, 0xB58CFF, 0xFFFFFF};
    private static final List<Streak> STREAKS = new ArrayList<>();
    private static final List<Shard> SHARDS = new ArrayList<>();

    static void start(boolean dawn) {
        RandomSource random = RandomSource.create(dawn ? 791 : 792);
        STREAKS.clear();
        SHARDS.clear();
        for (int i = 0; i < STREAK_COUNT; i++) STREAKS.add(createStreak(random));
        for (int i = 0; i < SHARD_COUNT; i++) SHARDS.add(createShard(random));
    }

    private static Streak createStreak(RandomSource random) {
        float x = random.nextFloat() - 0.5f;
        float y = random.nextFloat() * 0.6f + 0.2f;
        float z = random.nextFloat() - 0.5f;
        Vec3 axis = new Vec3(new Vector3f(x, y, z).normalize());
        float angle = random.nextFloat() * Mth.TWO_PI;
        float speed = 0.07f + random.nextFloat() * 0.08f;
        if (!random.nextBoolean()) speed = -speed;
        float radius = 0.55f + random.nextFloat() * 0.45f;
        float from = random.nextFloat() * 170;
        return new Streak(axis, angle, speed, radius, from, 35 + random.nextFloat() * 30);
    }

    private static Shard createShard(RandomSource random) {
        float x = (float) random.nextGaussian();
        float y = (float) random.nextGaussian() * 0.6f + 0.2f;
        float z = (float) random.nextGaussian();
        Vec3 direction = new Vec3(new Vector3f(x, y, z).normalize());
        float[] rgb = Draw.toRgb(SHARD_COLOURS[random.nextInt(SHARD_COLOURS.length)]);
        float speed = 0.22f + random.nextFloat() * 0.3f;
        float from = 300 + random.nextFloat() * 40;
        float lasts = 22 + random.nextFloat() * 16;
        return new Shard(direction, speed, from, lasts, 0.12f + random.nextFloat() * 0.2f, rgb);
    }

    static void tick(double frame, Vec3 boss, float height, Vec3 dome) {
        ClientLevel level = Minecraft.getInstance().level;
        if (frame < 200) pullInLight(level, dome);
        if (frame >= 150 && frame < 228) spawnSparks(level, dome);
        if (frame >= 440 && frame < 570) spawnDust(level, boss);
        if (frame >= REVEALED) spawnGlitter(level, boss, height);
    }

    private static void pullInLight(ClientLevel level, Vec3 dome) {
        RandomSource random = level.getRandom();
        for (int i = 0; i < 3; i++) {
            double x = random.nextGaussian();
            double y = Math.abs(random.nextGaussian()) * 0.8;
            Vec3 direction = new Vec3(x, y, random.nextGaussian()).normalize();
            Vec3 from = dome.add(direction.scale(11 + random.nextDouble() * 6));
            Vec3 speed = dome.subtract(from).scale(0.07);
            level.addParticle(ParticleTypes.END_ROD, from.x, from.y, from.z, speed.x, speed.y, speed.z);
        }
    }

    private static void spawnSparks(ClientLevel level, Vec3 dome) {
        RandomSource random = level.getRandom();
        for (int i = 0; i < 4; i++) {
            double x = dome.x + random.nextGaussian() * 1.5;
            double y = dome.y + random.nextGaussian() * 1.2;
            double z = dome.z + random.nextGaussian() * 1.5;
            level.addParticle(ParticleTypes.ELECTRIC_SPARK, x, y, z, 0, 0.05, 0);
        }
    }

    private static void spawnDust(ClientLevel level, Vec3 boss) {
        RandomSource random = level.getRandom();
        for (int i = 0; i < 2; i++) {
            double angle = random.nextDouble() * Mth.TWO_PI;
            double distance = 2 + random.nextDouble() * 9;
            double cos = Math.cos(angle);
            double sin = Math.sin(angle);
            level.addParticle(ParticleTypes.CLOUD, boss.x + cos * distance, boss.y + 0.15, boss.z + sin * distance,
                    cos * 0.02, 0.004, sin * 0.02);
        }
    }

    private static void spawnGlitter(ClientLevel level, Vec3 boss, float height) {
        RandomSource random = level.getRandom();
        for (int i = 0; i < 2; i++) {
            double x = boss.x + random.nextGaussian() * 2.5;
            double y = boss.y + random.nextDouble() * height;
            double z = boss.z + random.nextGaussian() * 2.5;
            level.addParticle(ParticleTypes.END_ROD, x, y, z, 0, 0.03, 0);
        }
    }

    static void draw(WorldRenderContext context, UltraBurstCinematic scene, double frame) {
        GlowQuads quads = new GlowQuads(context);
        Vec3 centre = scene.bossPos.add(0, scene.bossHeight * 0.45, 0);
        drawDome(quads, frame, scene);
        if (frame < 200) drawStreaks(quads, frame, scene.domeCentre(), scene.getDomeRadius());
        drawCore(quads, frame, centre);
        drawCrystal(quads, frame, scene);
        drawHeadFlash(quads, frame, scene);
        drawBurst(quads, frame, centre);
        drawShards(quads, frame, centre);
        drawAura(quads, frame, scene);
        quads.draw();
    }

    private static void drawCore(GlowQuads quads, double frame, Vec3 centre) {
        float alpha = fade(frame, 120, 280, 300, 314);
        if (alpha <= 0) return;
        float growth = smooth(frame, 150, 290);
        quads.addSprite(centre, 1.5 + 3.5 * growth, 1f, 1f, 0.75f, alpha);
        quads.addSprite(centre, 4 + 6 * growth, 0.9f, 1f, 0.5f, alpha * 0.35f);
    }

    private static void drawCrystal(GlowQuads quads, double frame, UltraBurstCinematic scene) {
        float alpha = fade(frame, 176, 182, 290, 296);
        if (alpha <= 0 || scene.coreAxis.lengthSqr() <= 1e-4) return;
        quads.addStretchedSprite(scene.corePos, scene.coreAxis, 1.1, 0.5, 1f, 1f, 1f, 0.7f * alpha);
        quads.addStretchedSprite(scene.corePos, scene.coreAxis, 1.5, 0.9, 0.85f, 0.95f, 1f, 0.15f * alpha);
    }

    private static void drawHeadFlash(GlowQuads quads, double frame, UltraBurstCinematic scene) {
        float flash = fade(frame, 172, 182, 192, 210);
        if (flash <= 0) return;
        Vec3 head = scene.getHeadTop();
        quads.addSprite(head, (0.5f + 1.3f * flash) * scene.sizeFactor, 1f, 1f, 0.95f, flash);
        quads.addSprite(head, (1.2f + 2.4f * flash) * scene.sizeFactor, 0.75f, 1f, 1f, flash * 0.35f);
    }

    private static void drawShards(GlowQuads quads, double frame, Vec3 centre) {
        for (Shard shard : SHARDS) {
            double age = frame - shard.from;
            double life = age / shard.lasts;
            if (life < 0 || life > 1) continue;
            double distance = shard.speed * age * (1 - 0.35 * life);
            Vec3 pos = centre.add(shard.direction.scale(distance));
            float alpha = (float) (Math.min(1, age / 3) * (1 - life));
            quads.addSprite(pos, shard.size, shard.rgb[0], shard.rgb[1], shard.rgb[2], alpha);
            quads.addSprite(pos, shard.size * 0.45f, 1f, 1f, 1f, alpha * 0.8f);
        }
    }

    private static void drawAura(GlowQuads quads, double frame, UltraBurstCinematic scene) {
        float alpha = fade(frame, REVEALED, 400, 680, 698);
        if (alpha <= 0) return;
        float pulse = 0.8f + 0.2f * Mth.sin((float) frame * 0.15f);
        Vec3 centre = scene.bossPos.add(0, scene.bossHeight * 0.55, 0);
        quads.addSprite(centre, Math.max(4, scene.bossHeight * 0.7f), 1f, 0.95f, 0.75f, alpha * 0.18f * pulse);
    }

    private static void drawDome(GlowQuads quads, double frame, UltraBurstCinematic scene) {
        float alpha = fade(frame, 0, 25, 236, 262);
        if (alpha <= 0) return;
        Vec3 centre = scene.domeCentre();
        double radius = 1.5 + (scene.getDomeRadius() - 1.5) * smooth(frame, 0, 45);
        double lowest = Math.asin(Mth.clamp((scene.bossPos.y - centre.y) / radius, -1, 1));
        double span = Math.PI / 2 - lowest;
        float inside = (float) Mth.clamp((radius - quads.cam.distanceTo(centre)) / 1.5, 0, 1);

        Vec3[][] points = new Vec3[DOME_RINGS + 1][DOME_SEGMENTS + 1];
        float[][] glow = new float[DOME_RINGS + 1][DOME_SEGMENTS + 1];
        for (int i = 0; i <= DOME_RINGS; i++) {
            double pitch = lowest + span * i / DOME_RINGS;
            double groundGlow = 0.25 * Math.pow(1 - (pitch - lowest) / span, 6);
            for (int k = 0; k <= DOME_SEGMENTS; k++) {
                double yaw = Mth.TWO_PI * k / DOME_SEGMENTS;
                Vec3 out = new Vec3(Math.cos(pitch) * Math.cos(yaw), Math.sin(pitch), Math.cos(pitch) * Math.sin(yaw));
                points[i][k] = centre.add(out.scale(radius));
                double rim = 1 - Math.abs(out.dot(points[i][k].subtract(quads.cam).normalize()));
                double outsideGlow = 0.05 + 0.75 * Math.pow(rim, 3) + groundGlow;
                glow[i][k] = (float) Mth.lerp(inside, outsideGlow, 0.7 + 0.3 * rim) * alpha;
            }
        }

        float r = Mth.lerp(inside, 0.85f, 1f);
        float g = Mth.lerp(inside, 1f, 0.96f);
        float b = Mth.lerp(inside, 0.55f, 0.78f);
        for (int i = 0; i < DOME_RINGS; i++) {
            for (int k = 0; k < DOME_SEGMENTS; k++) {
                quads.addQuad(points[i][k], points[i][k + 1], points[i + 1][k + 1], points[i + 1][k], r, g, b,
                        glow[i][k], glow[i][k + 1], glow[i + 1][k + 1], glow[i + 1][k]);
            }
        }
    }

    private static void drawStreaks(GlowQuads quads, double frame, Vec3 centre, double domeRadius) {
        float alpha = fade(frame, 0, 10, 180, 200);
        Vec3[] trail = new Vec3[12];
        for (Streak streak : STREAKS) {
            double life = (frame - streak.from) / streak.lasts;
            if (life < 0 || life > 1) continue;
            Vec3 across = streak.axis.cross(new Vec3(0, 1, 0)).normalize();
            Vec3 along = streak.axis.cross(across).normalize();
            for (int i = 0; i < trail.length; i++) {
                double age = frame - streak.from - i * 1.2;
                double angle = streak.angle + streak.speed * age;
                double radius = streak.radius * domeRadius * (1 - 0.55 * Mth.clamp(age / streak.lasts, 0, 1));
                trail[i] = centre.add(across.scale(Math.cos(angle) * radius)).add(along.scale(Math.sin(angle) * radius));
            }
            quads.addRibbon(trail, 0.12f, true, 1f, 1f, 0.85f, alpha * Mth.sin((float) (life * Math.PI)));
        }
    }

    private static void drawBurst(GlowQuads quads, double frame, Vec3 centre) {
        float alpha = fade(frame, 294, 304, 355, 372);
        if (alpha <= 0) return;
        float growth = smooth(frame, 294, 330);
        quads.addSprite(centre, 6 + 10 * growth, 1f, 0.85f, 0.55f, alpha);
        quads.addSprite(centre, 3 + 4 * growth, 1f, 1f, 0.95f, alpha);
        RandomSource random = RandomSource.create(800);
        for (int i = 0; i < BURST_RAYS; i++) {
            double angle = Mth.TWO_PI * i / BURST_RAYS + random.nextDouble() * 0.15 + frame * 0.004;
            double length = (10 + random.nextDouble() * 22) * (0.4 + 0.6 * growth);
            double width = 0.25 + random.nextDouble() * 0.45;
            Vec3 tip = centre.add(quads.toScreenPlane(Math.cos(angle), Math.sin(angle)).scale(length));
            Vec3 side = quads.toScreenPlane(-Math.sin(angle), Math.cos(angle)).scale(width);
            float warm = random.nextFloat() * 0.25f;
            quads.addQuad(centre.add(side), centre.subtract(side), tip, tip, 1f, 1f - warm, 0.8f - warm,
                    alpha * 0.8f, alpha * 0.8f, 0, 0);
        }
    }

    static void drawScreen(GuiGraphics g, double frame) {
        tintScreen(g, 1 - ramp(frame, 0, 6), 0x000000);
        tintScreen(g, 0.2f * fade(frame, 172, 178, 226, 240), 0xFFF2C8);
        tintScreen(g, 0.85f * fade(frame, 284, 290, 310, 315), 0xFFFFFF);
        if (frame >= 315 && frame < REVEALED) tintScreen(g, Mth.lerp(smooth(frame, 315, 362), 0.35f, 0.92f), 0xFFC27A);
        if (frame >= 358 && frame < REVEALED) tintScreen(g, smooth(frame, 358, 366), 0xFFFFFF);
        if (frame >= REVEALED && frame < 400) {
            float t = ramp(frame, REVEALED, 394);
            float alpha = Mth.lerp(t, 0.95f, 0.55f) * (1 - smooth(frame, 393, 400));
            tintScreen(g, alpha, mixColours(t, 0xFFF4C0, 0xF2D266));
        }
        tintScreen(g, 0.2f * fade(frame, 396, 400, 404, 408), 0x50306E);
        tintScreen(g, 0.85f * fade(frame, 408, 410, 412, 436), 0xE6FF8C);
        tintScreen(g, 0.15f * fade(frame, 454, 470, 540, 562), 0xD8E0F0);
        tintScreen(g, ramp(frame, 690, 698), 0x000000);
    }

    private static int mixColours(float amount, int from, int to) {
        int r = Math.round(Mth.lerp(amount, from >> 16 & 255, to >> 16 & 255));
        int g = Math.round(Mth.lerp(amount, from >> 8 & 255, to >> 8 & 255));
        int b = Math.round(Mth.lerp(amount, from & 255, to & 255));
        return r << 16 | g << 8 | b;
    }
}
