package dev.hyperspacewormholes.wormholes.client.burnssky;

import static dev.hyperspacewormholes.wormholes.client.burnssky.EffectDrawer.addVertex;
import static dev.hyperspacewormholes.wormholes.client.burnssky.EffectDrawer.clamp;
import static dev.hyperspacewormholes.wormholes.client.burnssky.EffectDrawer.toLight;
import static dev.hyperspacewormholes.wormholes.zmove.BurnsSkyTimeline.*;

import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.hyperspacewormholes.wormholes.client.render.WarpRenderTypes;
import java.util.List;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;

// Drawn flat on the screen, where -1 to 1 is one side to the other
final class ScreenEffects {
    private static final int[] PURPLE = {152, 0, 255};
    private static final int CHARGE_WARM = at(285);
    private static final int ZOOM_LINE_COUNT = 70;
    private static final float ZOOM_LINES_END = 2.2f;
    private static final int RISING_LINE_COUNT = 40, RISING_LINE_PARTS = 3;
    private static final int YELLOW = 130, PLAIN_WHITE = 255;

    private final EffectDrawer draw;
    private final double age;
    private final long seed;

    ScreenEffects(EffectDrawer draw, double age, long seed) {
        this.draw = draw;
        this.age = age;
        this.seed = seed;
    }

    void drawWashes(List<float[]> insideBall) {
        float warm = 0;
        if (age >= CHARGE_WARM && age < THROW) warm = (float) (0.07 * Math.min(1, (age - CHARGE_WARM) / 10));
        if (age >= WARM && age < EFFECTS_END) {
            warm = (float) (0.09 * Math.min(1, (age - WARM) / 10) * Mth.clamp((EFFECTS_END - age) / 6, 0, 1));
        }
        // Taking purple away is what makes everything look warmer
        if (warm > 0) drawWash(WarpRenderTypes.BurnsSky.SCREEN_TAKE_AWAY, toLight(PURPLE, warm));
        for (float[] wash : insideBall) drawWash(WarpRenderTypes.BurnsSky.SCREEN_LIGHT, wash);
    }

    private void drawWash(WarpRenderTypes.BurnsSky blend, float[] colour) {
        VertexConsumer out = draw.begin(EffectDrawer.GLOW, blend, new Matrix4f(), false);
        for (float[] corner : EffectDrawer.CORNERS) {
            addVertex(out, toScreenX(corner[0] * 1.1f), toScreenY(corner[1] * 1.1f), -1f, 0.5f, 0.5f, colour, 1);
        }
    }

    void drawZoomLines(Vec3 focus) {
        float strength = 0;
        for (int[] range : ZOOM_LINES) {
            if (age >= range[0] && age < range[1]) strength = getFade(range[0], range[1]);
        }
        if (strength <= 0) return;
        Vector4f clip = draw.projection.transform(draw.view.transform(new Vector4f(draw.toCameraPos(focus), 1f)));
        float focusX = 0, focusY = 0;
        if (clip.w >= 0.1f) {
            focusX = Mth.clamp(clip.x / clip.w, -0.8f, 0.8f);
            focusY = Mth.clamp(clip.y / clip.w, -0.8f, 0.8f);
        }
        VertexConsumer out = draw.begin(WarpRenderTypes.SCREEN, new Matrix4f());
        float aspect = draw.projection.m11() / draw.projection.m00();
        for (int i = 0; i < ZOOM_LINE_COUNT; i++) {
            Rolls rolls = new Rolls(seed + (long) age * 7 + i);
            double angle = rolls.next() * Math.PI * 2;
            float dx = (float) Math.cos(angle);
            float dy = (float) Math.sin(angle) * aspect;
            float inner = (float) (0.75 + 0.6 * rolls.next());
            float width = (float) (0.004 + 0.01 * rolls.next());
            float x = focusX + dx * ZOOM_LINES_END, y = focusY + dy * ZOOM_LINES_END;
            float sideX = -dy * width, sideY = dx * width;
            int alpha = (int) (strength * (90 + 100 * rolls.next()));
            addScreenVertex(out, focusX + dx * inner, focusY + dy * inner, PLAIN_WHITE, alpha);
            addScreenVertex(out, x + sideX, y + sideY, PLAIN_WHITE, alpha);
            addScreenVertex(out, x - sideX, y - sideY, PLAIN_WHITE, alpha);
            // Quads need a fourth corner and this is only a triangle
            addScreenVertex(out, x - sideX, y - sideY, PLAIN_WHITE, alpha);
        }
    }

    void drawRisingLines() {
        if (age < LINES_UP_FROM || age >= LINES_UP_TO) return;
        float strength = getFade(LINES_UP_FROM, LINES_UP_TO);
        VertexConsumer out = draw.begin(WarpRenderTypes.SCREEN, new Matrix4f());
        for (int i = 0; i < RISING_LINE_COUNT; i++) {
            Rolls rolls = new Rolls(seed + 2024L + i);
            float x = (float) (rolls.next() * 2 - 1);
            float speed = (float) (0.15 + 0.15 * rolls.next());
            float length = (float) (0.3 + 0.5 * rolls.next());
            float y = (float) (((age * speed + rolls.next() * 3) % 3) - 1.5 - length);
            float halfWidth = (float) (0.002 + 0.004 * rolls.next());
            for (int part = 0; part < RISING_LINE_PARTS; part++) {
                float bottom = y + length * part / RISING_LINE_PARTS;
                float top = y + length * (part + 1) / RISING_LINE_PARTS;
                int alpha = (int) (strength * 160 * (part + 1) / RISING_LINE_PARTS);
                addScreenVertex(out, x - halfWidth, bottom, YELLOW, alpha);
                addScreenVertex(out, x + halfWidth, bottom, YELLOW, alpha);
                addScreenVertex(out, x + halfWidth, top, YELLOW, alpha);
                addScreenVertex(out, x - halfWidth, top, YELLOW, alpha);
            }
        }
    }

    private float getFade(int from, int to) {
        return clamp(Math.min((age - from) / 3, (to - age) / 3));
    }

    private float toScreenX(float x) {
        return (x + draw.projection.m20()) / draw.projection.m00();
    }

    private float toScreenY(float y) {
        return (y + draw.projection.m21()) / draw.projection.m11();
    }

    private void addScreenVertex(VertexConsumer out, float x, float y, int blue, int alpha) {
        out.addVertex(toScreenX(x), toScreenY(y), -1f).setColor(255, 255, blue, alpha);
    }
}
