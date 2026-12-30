package dev.hyperspacewormholes.wormholes.client.burnssky;

import static dev.hyperspacewormholes.wormholes.client.burnssky.EffectDrawer.*;
import static dev.hyperspacewormholes.wormholes.zmove.BurnsSkyTimeline.*;

import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

// Sizes times GAME_UNIT are the game's own
final class ChargeEffects {
    private static final int[] BIRTH_GREEN = {50, 255, 0};
    private static final int[] DASHED_GOLD = {255, 240, 120};
    private static final int[][] RAY_COLOURS = {{255, 220, 60}, {120, 255, 60}, {80, 160, 255}, {255, 90, 30}};
    private static final int[][] MOTE_COLOURS = {{200, 255, 255}, {130, 120, 255}, {255, 240, 170}};
    private static final int BIRTH_STREAKS = 14, BIRTH_STREAK_TICKS = 6;
    private static final double FADE_TICKS = 4;
    private static final double VORTEX_SIZE = 410;
    private static final int MOTES_PER_TICK = 3;
    private static final int MOTES_GROWN = at(205), MOTES_GROW_AGAIN = at(275), MOTES_FULL = at(322);
    private static final double HELIX_RADIUS = 530;
    private static final double HELIX_BOTTOM = -390, HELIX_BEND = -141, HELIX_RAISE = 50;
    private static final double HELIX_BEND_AT = 0.8;
    private static final double HELIX_HALF_TURNS = 3.5, HELIX_SPIN = 0.09;
    private static final double HELIX_SCALE = 5, HELIX_SCALE_Y = 10;
    private static final double BURST_RING_SIZE = 165 * 2.2;
    private static final double BURST_RING_TICKS = 49 * 2.0 / 3;
    private static final int RAY_COUNT = 28;
    private static final int GLITTER_COUNT = 40, GLITTER_TICKS = 18;
    private static final long BIRTH_SEED = 104729, MOTE_SEED = 31;
    private static final long BURST_SEED = 7777, RAY_SEED = 131;
    private static final long GLITTER_SEED = 99991;
    private static final Atlas VORTEX = new Atlas(getTexture("vortex"), 4, 2);
    private static final Atlas SMOKE_RING = new Atlas(getTexture("ring"), 2, 2);
    private static final ResourceLocation STRIP_DASHED = getTexture("strip_dashed");
    private static final ResourceLocation[] GLITTER = getParticleFrames("glitter_", 8);

    private final EffectDrawer draw;
    private final Vec3 ball;
    private final double radius;
    private final double age;
    private final long seed;

    ChargeEffects(EffectDrawer draw, Vec3 ball, double age, long seed) {
        this.draw = draw;
        this.ball = ball;
        this.age = age;
        this.seed = seed;
        radius = getBallRadius(age);
    }

    static double getHelixReach() {
        return HELIX_RADIUS * HELIX_SCALE * GAME_UNIT;
    }

    void drawBirthLight(Vec3 mouth) {
        double t = (age - LIGHT_BORN) / (BALL_SMALL - LIGHT_BORN);
        float flash = clamp(1 - (age - LIGHT_BORN) / 8);
        VertexConsumer glow = draw.begin(EffectDrawer.GLOW);
        draw.addGlow(glow, mouth, 0.6 + 2.5 * flash, toLight(BIRTH_GREEN, flash));
        draw.addGlow(glow, mouth, 0.8f, toLight(EffectDrawer.PALE_YELLOW, clamp((age - LIGHT_BORN) / FADE_TICKS) * clamp((1 - t) * 3)));
        if (age < STRIPES) return;
        VertexConsumer streaks = draw.beginRepeating(EffectDrawer.STRIP);
        for (int i = 0; i < BIRTH_STREAKS; i++) {
            Rolls rolls = new Rolls(seed ^ (i * BIRTH_SEED));
            double start = STRIPES + rolls.next() * (BALL_SMALL - STRIPES - BIRTH_STREAK_TICKS);
            double life = (age - start) / BIRTH_STREAK_TICKS;
            if (life < 0 || life >= 1) continue;
            Vector3f dir = rolls.getLastDirection();
            Vec3 end = mouth.add(dir.x * 2.5, Math.abs(dir.y) * 2.5, dir.z * 2.5);
            float[] colour = toLight(EffectDrawer.PALE_YELLOW, (float) (1 - life));
            draw.addRibbon(streaks, mouth, end, (float) (0.12 * (1 - life)), 0, 1, colour);
        }
    }

    void drawVortex() {
        double scale = lerp(age, GROW_3_FROM, GROW_3_TO, 0.1, 2);
        if (age < BALL_SMALL) scale = lerp(age, BALL, BALL_SMALL, 0.05, 0.1);
        float fade = (float) (Math.min(1, (age - BALL) / FADE_TICKS) * Math.min(1, (VORTEX_END - age) / FADE_TICKS));
        float half = (float) (VORTEX_SIZE * scale * GAME_UNIT);
        float[] uv = VORTEX.getLoopingUv((int) ((age - BALL) / 3));
        draw.addBillboard(draw.begin(VORTEX.texture()), ball, half, half, 0f, uv, toLight(EffectDrawer.WHITE, fade));
        float pulse = (float) (0.18 * fade * (0.8 + 0.2 * Math.sin(age * 0.2)));
        draw.addGlow(draw.begin(EffectDrawer.GLOW), ball, radius * 4 + 1, toLight(EffectDrawer.LIME, pulse));
        drawMotes(fade);
    }

    private void drawMotes(float fade) {
        VertexConsumer motes = draw.beginRepeating(EffectDrawer.STRIP);
        double grow = lerp(age, MOTES_GROW_AGAIN, MOTES_FULL, 2, 5);
        if (age < MOTES_GROWN) grow = lerp(age, BALL, MOTES_GROWN, 0.2, 2);
        for (int i = 0; i < (VORTEX_END - BALL) * MOTES_PER_TICK; i++) {
            Rolls rolls = new Rolls(seed + i * MOTE_SEED);
            double t = (age - (BALL + i / (double) MOTES_PER_TICK)) / (12 + rolls.next() * 10);
            if (t < 0 || t >= 1) continue;
            Vector3f dir = rolls.nextDirection();
            double distance = Mth.lerp(t * t, radius + (1 + rolls.next() * 2) * grow, radius * 0.7);
            double length = (0.3 + 0.8 * t) * grow * 0.5;
            float[] colour = toLight(rolls.pickColour(MOTE_COLOURS), (float) (fade * Math.min(1, t * 4) * 0.9));
            draw.addRibbon(motes, move(ball, dir, distance), move(ball, dir, distance + length),
                    (float) (0.04 * grow + 0.03), 0, 1, colour);
        }
    }

    void drawHelices() {
        double fadeIn = smooth((age - HELICES) / (HELICES_FADE_IN - HELICES));
        float fade = (float) (fadeIn * Math.min(1, (VORTEX_END - age) / FADE_TICKS));
        if (fade <= 0) return;
        VertexConsumer solid = draw.beginRepeating(EffectDrawer.STRIP);
        float[] gold = toLight(EffectDrawer.GOLD, fade * 0.9f);
        for (int helix = 0; helix < 2; helix++) drawHelix(solid, helix, 0.6f, 1f, gold);
        VertexConsumer dashed = draw.beginRepeating(STRIP_DASHED);
        float[] pale = toLight(DASHED_GOLD, fade * 0.7f);
        for (int helix = 0; helix < 2; helix++) drawHelix(dashed, helix, 1f, 0.5f, pale);
    }

    private void drawHelix(VertexConsumer out, int helix, float thickness, float stretch, float[] colour) {
        double scale = lerp(age, HELICES, GROW_3_TO, 0.5, HELIX_SCALE);
        double scaleY = lerp(age, HELICES, GROW_3_TO, 0.5, HELIX_SCALE_Y);
        Vec3 prev = getHelixPos(scale, scaleY, helix, 0);
        double prevAlong = 0;
        for (int i = 1; i <= EffectDrawer.SEGMENTS; i++) {
            double along = (double) i / EffectDrawer.SEGMENTS;
            Vec3 next = getHelixPos(scale, scaleY, helix, along);
            float width = (float) (Mth.lerp(along, 1.2, 0.3) * scale / HELIX_SCALE + 0.1);
            float v0 = (float) (prevAlong * 6 - age * 0.06) * stretch;
            float v1 = (float) (along * 6 - age * 0.06) * stretch;
            draw.addRibbon(out, prev, next, width * thickness, v0, v1, colour);
            prev = next;
            prevAlong = along;
        }
    }

    private Vec3 getHelixPos(double scale, double scaleY, int helix, double along) {
        int direction = helix == 0 ? 1 : -1;
        double angle = direction * (along * Math.PI * HELIX_HALF_TURNS + age * HELIX_SPIN) + helix * Math.PI;
        double across = Mth.lerp(Math.pow(along, 0.7), HELIX_RADIUS * scale * GAME_UNIT, radius * 0.8);
        double bottom = (HELIX_BOTTOM * scaleY + HELIX_RAISE) * GAME_UNIT;
        double bend = (HELIX_BEND * scaleY + HELIX_RAISE) * GAME_UNIT;
        double y;
        if (along < HELIX_BEND_AT) y = Mth.lerp(along / HELIX_BEND_AT, bottom, bend);
        else y = Mth.lerp((along - HELIX_BEND_AT) / 0.2, bend, 0);
        return moveAround(ball, angle, across, y);
    }

    void drawBursts() {
        for (int ringAt : RINGS) {
            double t = (age - ringAt) / BURST_RING_TICKS;
            if (t < 0 || t >= 1) continue;
            float half = (float) (BURST_RING_SIZE * GAME_UNIT * getBallScale(age));
            draw.addFlat(draw.begin(SMOKE_RING.texture()), ball.subtract(0, radius * 0.2, 0), half,
                    SMOKE_RING.getUv((int) (t * 4)), toLight(EffectDrawer.WHITE, clamp((1 - t) * 3) * 0.8f));
        }
        drawRays();
        drawGlitter();
    }

    private void drawRays() {
        for (int r = 0; r < RAYS.length; r++) {
            // at(30) is below 0 because the move only starts at frame 100. The rays play backwards and end at RAYS
            double t = (age - RAYS[r]) / at(30);
            if (t < 0 || t >= 1) continue;
            double scale = lerp(age, RAYS[1], at(494), 10, 15);
            if (r == 0) scale = lerp(age, RAYS[0], at(462), 3, 10);
            VertexConsumer rays = draw.beginRepeating(EffectDrawer.STRIP);
            for (int i = 0; i < RAY_COUNT; i++) {
                Rolls rolls = new Rolls(seed + r * BURST_SEED + i * RAY_SEED);
                Vector3f dir = rolls.nextDirection();
                double length = radius * 0.4 + scale * 0.35 * (0.5 + rolls.next());
                float[] colour = toLight(rolls.pickColour(RAY_COLOURS), (float) ((1 - t) * Math.min(1, t * 6)));
                draw.addRibbon(rays, move(ball, dir, radius * 0.6), move(ball, dir, radius + length),
                        (float) (0.08 * scale), 0, 1, colour);
            }
        }
    }

    private void drawGlitter() {
        List<Sprite> grains = new ArrayList<>();
        for (int i = 0; i < GLITTER_COUNT; i++) {
            Rolls rolls = new Rolls(seed + GLITTER_SEED + i);
            double t = ((age - GROW_5) / GLITTER_TICKS + rolls.next()) % 1;
            Vec3 pos = move(ball, rolls.nextDirection(), radius * (1.6 - 0.6 * t));
            int frame = (int) (Math.sin(t * Math.PI) * (GLITTER.length - 0.01));
            grains.add(new Sprite(pos, (float) (radius * 0.06 + 0.15), frame, toLight(EffectDrawer.PALE_YELLOW, 1f)));
        }
        draw.drawSprites(GLITTER, grains);
    }
}
