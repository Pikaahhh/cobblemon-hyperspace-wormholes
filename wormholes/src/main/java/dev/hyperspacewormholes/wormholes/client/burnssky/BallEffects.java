package dev.hyperspacewormholes.wormholes.client.burnssky;

import static dev.hyperspacewormholes.wormholes.client.burnssky.EffectDrawer.*;
import static dev.hyperspacewormholes.wormholes.zmove.BurnsSkyTimeline.*;

import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.hyperspacewormholes.wormholes.client.render.WarpRenderTypes;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

// The ball is five cubes inside each other that spin at their own speeds
final class BallEffects {
    private record Shell(double size, double spin, float light, int[] colour) {}

    static final double REACH = 2.2;
    private static final int[][] TRAIL_COLOURS = {{255, 227, 0}, {255, 140, 0}, {0, 255, 170}};
    private static final int[] CHARTREUSE = {189, 255, 0};
    private static final Shell[] SHELLS = {
            new Shell(0.42, 0.01, 1f, EffectDrawer.WHITE),
            new Shell(0.62, -0.018, 0.9f, CHARTREUSE),
            new Shell(0.8, 0.012, 0.55f, new int[]{112, 240, 19}),
            new Shell(BALL_HALF, -0.007, 0.3f, new int[]{0, 220, 170}),
            new Shell(BALL_OUTER, -0.007, 0.12f, EffectDrawer.LIME)};
    private static final Shell CORE = SHELLS[0];
    private static final int OUTER_SHELL = SHELLS.length - 1;
    private static final int[] GROWTH_STEPS = {GROW_5, GROW_12_FROM, GROW_20_FROM};
    private static final double GROWTH_FLASH_TICKS = 8;
    private static final double HALO_SIZE = 1.9, INNER_HALO_SIZE = 1.25;
    private static final int TRAIL_TICKS = 14;
    private static final Atlas CUBE = new Atlas(getTexture("ball_cube"), 4, 4);

    private final EffectDrawer draw;
    private final Vec3 centre;
    private final double age;
    private final double radius;
    private final float alpha;
    private final List<float[]> washes = new ArrayList<>();

    BallEffects(EffectDrawer draw, Vec3 centre, double age) {
        this.draw = draw;
        this.centre = centre;
        this.age = age;
        radius = getBallRadius(age);
        alpha = Math.min(clamp((age - BALL) / 2), clamp((BALL_GONE - age) / 6));
    }

    List<float[]> getWashes() {
        return washes;
    }

    void drawCore() {
        if (alpha <= 0) return;
        float[] colour = toTint(EffectDrawer.WHITE, alpha, alpha);
        double half = radius * CORE.size;
        double spin = age * CORE.spin;
        if (isCameraInside(half, spin)) {
            washes.add(colour);
            return;
        }
        VertexConsumer out = draw.begin(CUBE.texture(), WarpRenderTypes.BurnsSky.SOLID, draw.view, false);
        addCube(out, half, spin, CUBE.getUv(0), colour);
    }

    void drawShells() {
        if (alpha <= 0) return;
        VertexConsumer out = draw.begin(CUBE.texture());
        for (int i = 1; i <= OUTER_SHELL; i++) {
            Shell shell = SHELLS[i];
            double half = radius * shell.size;
            double spin = age * shell.spin;
            if (isCameraInside(half, spin)) {
                washes.add(toLight(shell.colour, shell.light * alpha * 0.5f));
                continue;
            }
            // Each row of the texture is one shell and only the plain outer one needs colouring in
            int frame = i == OUTER_SHELL ? 1 : 4 * i + Math.floorMod((int) (age / 3), 4);
            int[] colour = i == OUTER_SHELL ? shell.colour : EffectDrawer.WHITE;
            addCube(out, half, spin, CUBE.getUv(frame), toLight(colour, shell.light * alpha));
        }

        float flash = 0;
        for (int step : GROWTH_STEPS) {
            if (age >= step) flash = Math.max(flash, clamp(1 - (age - step) / GROWTH_FLASH_TICKS));
        }
        double half = radius * BALL_OUTER;
        if (flash <= 0 || isCameraInside(half, 0)) return;
        addCube(out, half, 0, CUBE.getUv(1), toLight(EffectDrawer.WHITE, flash * alpha));
    }

    void drawHalo() {
        double half = radius * BALL_OUTER;
        if (alpha <= 0 || draw.toCameraPos(centre).length() < half * HALO_SIZE) return;
        VertexConsumer glow = draw.begin(EffectDrawer.GLOW);
        draw.addGlow(glow, centre, half * HALO_SIZE, toLight(EffectDrawer.LIME, 0.22f * alpha));
        draw.addGlow(glow, centre, half * INNER_HALO_SIZE, toLight(CHARTREUSE, 0.55f * alpha));
    }

    void drawTrail(Minecraft mc, BurnsSkyRun run, float partialTick, long seed) {
        VertexConsumer glow = draw.begin(EffectDrawer.GLOW);
        for (int spawn = (int) Math.max(THROW, age - TRAIL_TICKS); spawn <= (int) age && spawn < HIT; spawn++) {
            double life = (age - spawn) / TRAIL_TICKS;
            if (life < 0 || life >= 1) continue;
            Vec3 ballPos = run.getBallPos(mc, spawn, partialTick);
            double ballRadius = getBallRadius(spawn);
            for (int i = 0; i < 3; i++) {
                Rolls rolls = new Rolls(seed + spawn * 3L + i);
                Vec3 pos = move(ballPos, rolls.nextDirection(), ballRadius * 0.5 + ballRadius * 0.4 * life);
                float size = (float) (ballRadius * 0.45 * (1 - life) + 0.2);
                int[] colour = spawn < THROWN ? EffectDrawer.GOLD : TRAIL_COLOURS[i];
                draw.addGlow(glow, pos, size, toLight(colour, (float) (0.8 * (1 - life)) * draw.fadeNear(pos, size)));
            }
        }
    }

    private boolean isCameraInside(double half, double spin) {
        Vector3f d = draw.toCameraPos(centre).negate();
        float cos = (float) Math.cos(spin), sin = (float) Math.sin(spin);
        double x = d.x * cos + d.z * sin;
        double z = -d.x * sin + d.z * cos;
        double reach = half + 0.3;
        return Math.abs(x) < reach && Math.abs(d.y) < reach && Math.abs(z) < reach;
    }

    private void addCube(VertexConsumer out, double half, double spin, float[] uv, float[] colour) {
        Vector3f middle = draw.toCameraPos(centre);
        float h = (float) half;
        float cos = (float) Math.cos(spin), sin = (float) Math.sin(spin);
        Vector3f x = new Vector3f(cos * h, 0, sin * h);
        Vector3f y = new Vector3f(0, h, 0);
        Vector3f z = new Vector3f(-sin * h, 0, cos * h);
        Vector3f[][] faces = {{x, z, y}, {y, x, z}, {z, x, y}};
        for (Vector3f[] face : faces) {
            addQuad(out, new Vector3f(middle).add(face[0]), face[1], face[2], uv, colour);
            addQuad(out, new Vector3f(middle).sub(face[0]), face[1], face[2], uv, colour);
        }
    }
}
