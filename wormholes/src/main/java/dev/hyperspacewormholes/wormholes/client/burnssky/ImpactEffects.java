package dev.hyperspacewormholes.wormholes.client.burnssky;

import static dev.hyperspacewormholes.wormholes.client.burnssky.EffectDrawer.*;
import static dev.hyperspacewormholes.wormholes.zmove.BurnsSkyTimeline.*;

import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

final class ImpactEffects {
    private static final double FRAMES_PER_TICK = 1.5;
    private static final long SMOKE_SEED = 555, PUFF_SEED = 17;
    private static final long FIRE_SEED = 4242, ROUND_SEED = 7919;
    private static final long SPARK_SEED = 8080;

    private static final double CRACKS_REACH = 3300;
    private static final double CRACK_SIZE = 500;
    private static final int[] FLAME_GLOW = {255, 150, 40};
    private static final int FLAME_TICKS = 21;
    private static final double FLAME_RADIUS = 2258, OUTER_FLAME_RADIUS = 2940;
    private static final double FLAME_HEIGHT = 2.5;
    private static final double FLAME_LEAN = 0.3;
    private static final double FLAME_TILE = 2;
    private static final double FLAME_GLOW_WIDTH = 0.9;

    private static final double PIXEL = 0.5;
    private static final int DOME_PIXELS_ACROSS = 16, DOME_PIXELS_UP = 8;
    private static final double DOME_RADIUS = 115, DOME_HEIGHT = 57.5, DOME_RAISE = 30;
    private static final float DOME_FACING_LIGHT = 0.8f;
    private static final float[] DOME_TINT = {1, 1, 235 / 255f, 0};

    private static final int[][] PILLAR_COLOURS = {{255, 250, 190}, {255, 215, 60}, {255, 140, 30}, {235, 70, 25}};
    private static final double PILLAR_WIDTH = 330;
    private static final double PILLAR_HEIGHT = 1095, PILLAR_RAISE = 75;

    private static final int[] PRE_GLOW_GOLD = {255, 200, 60};
    private static final int[] PRE_GLOW_ORANGE = {255, 120, 20};
    private static final int[] PRE_GLOW_BLUE = {80, 160, 255};

    private static final int[][] SMOKE_COLOURS = {{255, 200, 110}, {250, 160, 80}, {190, 165, 150}, {150, 145, 140}};
    private static final int SMOKE_COUNT = 60, SMOKE_TICKS = 34;
    private static final int[][] FIRE_COLOURS =
            {{255, 255, 255}, {255, 245, 200}, {200, 200, 90}, {255, 200, 40}, {140, 80, 30}};
    private static final int FIRE_COUNT = 14, FIRE_TICKS = 16;
    private static final int[][] RAINBOW = {{254, 233, 65}, {0, 136, 254}, {243, 87, 148}, {120, 255, 200}, {255, 250, 90}};
    private static final int RING_COUNT = 8, RING_EVERY_TICKS = 13, RING_TICKS = 30;
    private static final double RING_WIDTH = 0.6;
    private static final int RING_REPEATS = 24;
    private static final int SPARK_COUNT = 40, SPARK_TICKS = 16;

    private static final Atlas CRACK_FRAMES = new Atlas(getTexture("cracks"), 2, 2);
    private static final Atlas FLAME_WALL = new Atlas(getTexture("flame_wall"), 1, 4);
    private static final Atlas DOME_LIGHT = new Atlas(getTexture("dome_light"), 1, 4);
    private static final Atlas PILLAR_FLAME = new Atlas(getTexture("pillar_flame"), 1, 8);
    private static final ResourceLocation RING_BAND = getTexture("ring_band");
    static final ResourceLocation[] SMOKE_PUFFS = getParticleFrames("big_smoke_", 12);
    private static final ResourceLocation[] EXPLOSION = getParticleFrames("explosion_", 16);
    private static final ResourceLocation[] SPARK = getParticleFrames("spark_", 8);

    private record Dome(VertexConsumer out, Vector3f at, int repeats, float[] uv, float fade) {
        void addVertex(int i, float radius, float up, boolean ledge) {
            float x = at.x + EffectDrawer.COS[i] * radius;
            float y = at.y + up;
            float z = at.z + EffectDrawer.SIN[i] * radius;
            Vector3f normal = ledge ? new Vector3f(0, 1, 0) : new Vector3f(EffectDrawer.COS[i], 0, EffectDrawer.SIN[i]);
            Vector3f towards = new Vector3f(x, y, z);
            float facing = 1;
            if (towards.lengthSquared() > 0) facing = Math.abs(normal.dot(towards.normalize()));
            float pixels = Math.min(1 - 0.5f / DOME_PIXELS_UP, up / (float) (PIXEL * DOME_PIXELS_UP));
            float brightness = fade * (DOME_FACING_LIGHT + (1 - DOME_FACING_LIGHT) * (1 - facing));
            float u = (float) i * repeats / EffectDrawer.SEGMENTS;
            EffectDrawer.addVertex(out, x, y, z, u, Mth.lerp(pixels, uv[3], uv[1]), DOME_TINT, brightness);
        }
    }

    private final EffectDrawer draw;
    private final Vec3 feet;
    private final double age;
    private final long seed;

    ImpactEffects(EffectDrawer draw, Vec3 feet, double age, long seed) {
        this.draw = draw;
        this.feet = feet;
        this.age = age;
        this.seed = seed;
    }

    static double getCracksReach() {
        return CRACKS_REACH * GAME_UNIT;
    }

    private float fadeOut(double ticks) {
        return clamp((EFFECTS_END - age) / ticks);
    }

    void drawGround() {
        double frame = (age - CRACKS) * FRAMES_PER_TICK;
        double crack = (frame - 4) / 6;
        double flames = (frame - 6) / (FLAME_TICKS * FRAMES_PER_TICK);
        if (crack >= 0) {
            float fade = clamp(frame / 4) * clamp((CRACKS_END - age) / 6);
            draw.addFlat(draw.begin(CRACK_FRAMES.texture()), feet.add(0, 0.04, 0), (float) (CRACK_SIZE * GAME_UNIT),
                    CRACK_FRAMES.getUv(Math.min((int) crack, 3)), toLight(EffectDrawer.WHITE, fade));
        }
        if (flames >= 0 && flames < 1) {
            float brightness = clamp((1 - flames) * 4);
            double rise = Math.min(1, flames * 6) * Math.min(1, (1 - flames) * 2.5);
            int picture = (int) (age / 2);
            drawFlameRing(FLAME_RADIUS * GAME_UNIT, rise, picture, brightness, 0f);
            drawFlameRing(OUTER_FLAME_RADIUS * GAME_UNIT, rise * 0.8, picture + 2, brightness * 0.8f, 0.37f);
        }
    }

    private void drawFlameRing(double radius, double rise, int picture, float brightness, float turn) {
        double height = FLAME_HEIGHT * Math.max(0.2, rise);
        int tiles = Math.max(1, (int) Math.round(radius * Math.PI * 2 / FLAME_TILE));
        float[] uv = FLAME_WALL.getLoopingUv(picture);
        Wall wall = new Wall(radius, height * FLAME_LEAN, height, turn, tiles);
        draw.addWall(draw.beginRepeating(FLAME_WALL.texture()), feet, wall, uv[1], uv[3], toLight(EffectDrawer.WHITE, brightness));
        draw.addFloorRing(draw.beginRepeating(RING_BAND), feet, radius - FLAME_GLOW_WIDTH, radius + FLAME_GLOW_WIDTH,
                turn, tiles, toLight(FLAME_GLOW, brightness * 0.45f));
    }

    void drawDome() {
        double scale = lerp(age, DOME_SHRINK_FROM, DOME_SHRINK_TO, 8, 2);
        if (age < DOME_FULL) scale = lerp(age, DOME, DOME_FULL, 0.5, 8);
        double radius = DOME_RADIUS * scale * GAME_UNIT;
        double height = DOME_HEIGHT * scale * GAME_UNIT + DOME_RAISE * scale * GAME_UNIT;
        float fade = clamp((DOME_END - age) / 8);
        float[] uv = DOME_LIGHT.getLoopingUv((int) ((age - DOME) / 2));
        int repeats = Math.max(1, (int) Math.round(2 * Math.PI * radius / (PIXEL * DOME_PIXELS_ACROSS)));
        int steps = Math.max(1, (int) (height / PIXEL));
        Dome dome = new Dome(draw.beginRepeating(DOME_LIGHT.texture()), draw.toCameraPos(feet), repeats, uv, fade);
        for (int step = 0; step < steps; step++) {
            float radiusHere = getDomeRadius(radius, step, steps);
            float next = getDomeRadius(radius, step + 1, steps);
            if (radiusHere <= 0) continue;
            float low = (float) (step * PIXEL);
            float high = (float) ((step + 1) * PIXEL);
            for (int i = 0; i < EffectDrawer.SEGMENTS; i++) {
                dome.addVertex(i, radiusHere, low, false);
                dome.addVertex(i + 1, radiusHere, low, false);
                dome.addVertex(i + 1, radiusHere, high, false);
                dome.addVertex(i, radiusHere, high, false);
                if (next >= radiusHere) continue;
                dome.addVertex(i, next, high, true);
                dome.addVertex(i + 1, next, high, true);
                dome.addVertex(i + 1, radiusHere, high, true);
                dome.addVertex(i, radiusHere, high, true);
            }
        }
        float[] glow = toLight(EffectDrawer.WHITE, fade * 0.9f);
        draw.addOnFloor(draw.begin(EffectDrawer.GLOW_BANDS), feet, radius * 2.3, EffectDrawer.WHOLE, glow);
    }

    private static float getDomeRadius(double radius, int step, int steps) {
        if (step == steps) return 0;
        double t = (step + 0.5) / steps;
        return (float) (Math.round(radius * Math.sqrt(1 - t * t) / PIXEL) * PIXEL);
    }

    void drawPillar() {
        double scaleX = lerp(age, PILLAR_GROW_FROM, EFFECTS_END, 1, 6);
        double scaleY = lerp(age, PILLAR_GROW_FROM, EFFECTS_END, 0.5, 3);
        if (age < PILLAR_RISEN) {
            scaleX = lerp(age, PILLAR, PILLAR_RISEN, 0.05, 1);
            scaleY = lerp(age, PILLAR, PILLAR_RISEN, 0.05, 0.5);
        }
        double life = (age - PILLAR) / (EFFECTS_END - PILLAR);
        double radius = Math.max(0.75, PILLAR_WIDTH * scaleX * GAME_UNIT * 0.5);
        double height = Math.max(1, (PILLAR_HEIGHT * scaleY + PILLAR_RAISE) * GAME_UNIT);
        float fade = fadeOut(6) * clamp((age - PILLAR) / 3);

        Vec3 toCamera = new Vec3(draw.camera.x - feet.x, 0, draw.camera.z - feet.z);
        Vec3 across = new Vec3(1, 0, 0);
        if (toCamera.lengthSqr() >= 1e-6) across = new Vec3(toCamera.z, 0, -toCamera.x).normalize();
        int frame = Math.floorMod((int) (age / 2), 4) + (life < 0.5 ? 0 : 4);
        addQuad(draw.begin(PILLAR_FLAME.texture()), draw.toCameraPos(feet.add(0, height / 2, 0)),
                across.scale(radius).toVector3f(), new Vector3f(0, (float) (height / 2), 0),
                PILLAR_FLAME.getUv(frame), toLight(EffectDrawer.WHITE, fade));
        int[] glow = PILLAR_COLOURS[Math.min(3, (int) Math.round(life * 2) + 1)];
        draw.addOnFloor(draw.begin(EffectDrawer.GLOW_BANDS), feet, radius * 1.6, EffectDrawer.WHOLE, toLight(glow, fade * 0.45f));
    }

    void drawSmoke() {
        float fade = fadeOut(10);
        List<Sprite> puffs = new ArrayList<>();
        for (int i = 0; i < SMOKE_COUNT; i++) {
            double t = (age - (SMOKE + i * 1.6)) / SMOKE_TICKS;
            if (t < 0 || t >= 1) continue;
            Rolls rolls = new Rolls(seed + SMOKE_SEED + i * PUFF_SEED);
            double angle = rolls.next() * Math.PI * 2;
            double ring = 1.5 + 3 * rolls.next();
            float alpha = (float) (0.4 * Math.sin(Math.PI * t)) * fade;
            Vec3 pos = moveAround(feet, angle, ring, 0.8 + t * 2.5 + rolls.next());
            float half = (float) (0.75 + 0.75 * Math.floor(t * 3));
            float[] tint = toTint(getColour(SMOKE_COLOURS, t), alpha, alpha);
            puffs.add(new Sprite(pos, half, (int) (t * SMOKE_PUFFS.length), tint));
        }
        draw.drawSprites(SMOKE_PUFFS, puffs);
    }

    void drawPreGlow() {
        Vec3 core = feet.add(0, 1, 0);
        double since = age - PRE_GLOW;
        float strength = (float) (Math.min(1, since / 3) * (1 - since / (PRE_GLOW_END - PRE_GLOW)));
        float spin = (float) (age * 0.05);
        VertexConsumer glow = draw.begin(EffectDrawer.GLOW_BANDS);
        draw.addGlow(glow, core, 3f, toLight(EffectDrawer.WHITE, strength));
        draw.addGlow(glow, core, 5f, toLight(PRE_GLOW_GOLD, strength * 0.7f));
        draw.addGlow(glow, core, 7f, toLight(PRE_GLOW_ORANGE, strength * 0.4f));
        draw.addGlow(glow, core, 2f, toLight(PRE_GLOW_BLUE, strength * 0.5f));
        VertexConsumer cross = draw.beginRepeating(EffectDrawer.STRIP);
        float length = (float) (9 * strength + 1);
        float[] yellow = toLight(EffectDrawer.PALE_YELLOW, strength);
        draw.addBillboard(cross, core, 0.5f, length, spin, EffectDrawer.WHOLE, yellow);
        draw.addBillboard(cross, core, 0.5f, length, spin + (float) (Math.PI / 2), EffectDrawer.WHOLE, yellow);
    }

    void drawFireball() {
        double life = (age - FIREBALL) / (EFFECTS_END - FIREBALL);
        float fade = fadeOut(10);
        List<Sprite> puffs = new ArrayList<>();
        for (int i = 0; i < FIRE_COUNT; i++) {
            Rolls rolls = new Rolls(seed + FIRE_SEED + i);
            double cycle = (age - FIREBALL) / FIRE_TICKS + rolls.next();
            long round = (long) Math.floor(cycle);
            rolls.shift(round * ROUND_SEED);
            double angle = rolls.next() * Math.PI * 2;
            double ring = (0.5 + 1.5 * rolls.next()) * (1 + life);
            Vec3 pos = moveAround(feet, angle, ring, 0.6 + 2 * rolls.next() * (1 + life));
            float half = (float) (0.5 * Math.ceil((1 + rolls.next()) * (1 + life)));
            int frame = (int) ((cycle - round) * EXPLOSION.length);
            puffs.add(new Sprite(pos, half, frame, toLight(getColour(FIRE_COLOURS, life), 0.3f * fade)));
        }
        draw.drawSprites(EXPLOSION, puffs);

        VertexConsumer rings = draw.beginRepeating(RING_BAND);
        for (int i = 0; i < RING_COUNT; i++) {
            double t = (age - FIREBALL - i * RING_EVERY_TICKS) / RING_TICKS;
            if (t < 0 || t >= 1) continue;
            double radius = 1 + t * 9;
            draw.addFloorRing(rings, feet, radius - RING_WIDTH, radius + RING_WIDTH, i * 0.31f, RING_REPEATS,
                    toLight(RAINBOW[i % RAINBOW.length], (float) ((1 - t) * 0.8) * fade));
        }
    }

    void drawSparks() {
        float fade = fadeOut(6);
        List<Sprite> sparks = new ArrayList<>();
        for (int i = 0; i < SPARK_COUNT; i++) {
            Rolls rolls = new Rolls(seed + SPARK_SEED + i);
            double t = (age - (SPARKS + rolls.next() * (EFFECTS_END - SPARKS - 10))) / SPARK_TICKS;
            if (t < 0 || t >= 1) continue;
            double angle = rolls.next() * Math.PI * 2;
            double ring = 4 * rolls.next();
            int frame = Math.min(SPARK.length - 1, (int) ((1 - t) * SPARK.length));
            sparks.add(new Sprite(moveAround(feet, angle, ring, 2 + t * 10), 0.35f, frame, toLight(EffectDrawer.WHITE, fade)));
        }
        draw.drawSprites(SPARK, sparks);
    }
}
