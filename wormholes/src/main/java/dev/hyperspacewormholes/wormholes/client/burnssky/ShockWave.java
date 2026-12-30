package dev.hyperspacewormholes.wormholes.client.burnssky;

import static dev.hyperspacewormholes.wormholes.client.burnssky.EffectDrawer.*;
import static dev.hyperspacewormholes.wormholes.zmove.BurnsSkyTimeline.EFFECTS_END;
import static dev.hyperspacewormholes.wormholes.zmove.BurnsSkyTimeline.WAVE;
import static dev.hyperspacewormholes.wormholes.zmove.BurnsSkyTimeline.getWaveScale;

import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.hyperspacewormholes.wormholes.client.render.Noise;
import java.util.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

final class ShockWave {
    private static final int[] CLOUD_TOP = {255, 250, 190}, CLOUD = {255, 230, 110};
    private static final int[] CLOUD_FRONT = {240, 228, 200};
    private static final int[] CLOUD_BACK = {225, 195, 140};
    private static final int[][] DUST_COLOURS = {{255, 240, 190}, {230, 205, 150}, {185, 165, 135}};
    private static final double FULL_SCALE = 1.8;
    private static final double RADIUS = 44;
    private static final double HEIGHT = 13;
    private static final double WIDTH = 0.35;
    private static final double LEAN = 0.18;
    private static final double EDGE_WIDTH = 0.35;
    private static final float ALPHA = 0.45f;
    private static final int CLOUD_REPEATS = 8;
    private static final int EDGE_REPEATS = 48;
    private static final int DUST_COUNT = 32, DUST_TICKS = 14;
    private static final Atlas CLOUDS = new Atlas(getTexture("wave"), 1, 4);
    private static final ResourceLocation EDGE = getTexture("wave_edge");

    private final double radius;
    private final double height;
    private final double width;

    ShockWave(double age) {
        double scale = getWaveScale(age) / FULL_SCALE;
        radius = RADIUS * scale;
        height = HEIGHT * scale;
        width = Math.max(1, height * WIDTH);
    }

    double getReach() {
        return radius + height * LEAN + width * EDGE_WIDTH + 3;
    }

    void draw(EffectDrawer draw, Vec3 feet, double age, long seed) {
        float fade = clamp((EFFECTS_END - age) / 14) * clamp((age - WAVE) / 3);
        float turn = (float) Noise.toFraction(seed);
        int frame = (int) ((age - WAVE) / 3);

        VertexConsumer clouds = draw.beginRepeating(CLOUDS.texture());
        float[] back = CLOUDS.getLoopingUv(frame + 2);
        float[] front = CLOUDS.getLoopingUv(frame);
        double lean = height * LEAN;
        draw.addWall(clouds, feet, new Wall(radius - width * 0.7, lean * 0.5, height * 0.8, turn + 0.5f, CLOUD_REPEATS),
                back[1], back[3], toTint(CLOUD_BACK, fade, ALPHA * fade));
        draw.addWall(clouds, feet, new Wall(radius, lean, height, turn, CLOUD_REPEATS),
                front[1], front[3], toTint(CLOUD_FRONT, fade, ALPHA * fade));

        VertexConsumer edge = draw.beginRepeating(EDGE);
        double outside = radius + width * EDGE_WIDTH;
        draw.addWall(edge, feet, new Wall(outside, 0, height * 0.3, turn, EDGE_REPEATS), 0, 1, toLight(CLOUD_TOP, fade));
        draw.addFloorRing(edge, feet, radius - width, outside, turn, EDGE_REPEATS, toLight(CLOUD, fade * 0.6f));
        drawDust(draw, feet, age, fade, seed);
    }

    private void drawDust(EffectDrawer draw, Vec3 feet, double age, float fade, long seed) {
        List<Sprite> dust = new ArrayList<>(DUST_COUNT);
        for (int i = 0; i < DUST_COUNT; i++) {
            Rolls rolls = new Rolls(seed + 7483L + i * 13L);
            double t = ((age - WAVE) / DUST_TICKS + rolls.next()) % 1;
            double angle = (i + rolls.next()) * Math.PI * 2 / DUST_COUNT;
            Vec3 at = moveAround(feet, angle, radius - width * 0.4 + width * 0.5 * t, height * (0.05 + 0.12 * t));
            float half = (float) Math.max(0.5, 0.5 * Math.ceil(height * (0.12 + 0.08 * rolls.next()) * (1.2 + 0.8 * t)));
            float alpha = (float) (0.5 * Math.sin(Math.PI * t)) * fade * draw.fadeNear(at, half);
            float[] tint = toTint(getColour(DUST_COLOURS, t), alpha, alpha * ALPHA);
            dust.add(new Sprite(at, half, (int) (t * ImpactEffects.SMOKE_PUFFS.length), tint));
        }
        draw.drawSprites(ImpactEffects.SMOKE_PUFFS, dust);
    }
}
