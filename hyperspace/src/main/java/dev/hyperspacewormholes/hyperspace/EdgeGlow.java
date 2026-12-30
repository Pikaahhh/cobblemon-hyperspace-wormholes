package dev.hyperspacewormholes.hyperspace;

import com.mojang.blaze3d.vertex.BufferBuilder;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

class EdgeGlow {
    // The edge slowly creeps in and out. The greyscale shader has its own copy of this
    private static final float CREEP_DISTANCE = 0.5f;
    private static final double LIFT = 0.06;
    private static final Strip RAINBOW = new Strip(new float[]{0, 1.1f}, new float[]{0.2f, 0}, null);
    private static final Strip INNER_PINK =
            new Strip(new float[]{-0.34f, -0.08f}, new float[]{0, 0.65f}, new float[]{1, 0.4f, 0.9f});
    private static final Strip OUTER_BLUE =
            new Strip(new float[]{0.08f, 0.34f}, new float[]{0.65f, 0}, new float[]{0.35f, 0.9f, 1});
    private static final Strip WHITE_LINE = new Strip(new float[]{-0.08f, 0.08f}, new float[]{1, 1}, new float[]{1, 1, 1});
    private static final Strip[] STRIPS = {RAINBOW, INNER_PINK, OUTER_BLUE, WHITE_LINE};

    // A corner is x, y, z, red, green, blue and alpha
    private static final int CORNER_SIZE = 7;
    private static final int RED = 3, GREEN = 4, BLUE = 5, ALPHA = 6;

    private static final float[] fromCorners = new float[STRIPS.length * 2 * CORNER_SIZE];
    private static final float[] toCorners = fromCorners.clone();
    private static final float[] lowCorners = fromCorners.clone();
    private static final float[] highCorners = fromCorners.clone();

    private final BufferBuilder buffer;
    private final Vec3 cam;
    private final double time;
    private final float creepProgress;

    // Both arrays are the inner side then the outer one
    private record Strip(float[] distances, float[] alphas, float @Nullable [] colour) {}

    EdgeGlow(BufferBuilder buffer, Vec3 cam, double time, float creepProgress) {
        this.buffer = buffer;
        this.cam = cam;
        this.time = time;
        this.creepProgress = creepProgress;
    }

    void addLine(EdgeLine line, Frustum frustum) {
        float[] from = fromCorners, to = toCorners;
        int readyIndex = -1;
        for (int i = 0; i < line.getSegmentCount(); i++) {
            if (i % EdgeLine.CULL_GROUP == 0 && !frustum.isVisible(line.groupBounds[i / EdgeLine.CULL_GROUP])) {
                i += EdgeLine.CULL_GROUP - 1;
                continue;
            }
            EdgePoint p = line.points.get(i), q = line.getNext(i);
            if (!frustum.isVisible(line.getBounds(i))) continue;
            float along = line.getAlongAfter(i);
            if (readyIndex != i) fillCorners(from, p, p.along());
            fillCorners(to, q, along);
            if (p.y() == q.y()) {
                addStrips(from, to);
            } else {
                EdgePoint low = p.getMidpoint(q, along, p.y());
                EdgePoint high = p.getMidpoint(q, along, q.y());
                fillCorners(lowCorners, low, low.along());
                fillCorners(highCorners, high, high.along());
                addStrips(from, lowCorners);
                addStrips(highCorners, to);
                addStrips(lowCorners, highCorners);
            }
            float[] swapped = from;
            from = to;
            to = swapped;
            readyIndex = i + 1;
        }
    }

    private void fillCorners(float[] out, EdgePoint p, float along) {
        float shift = CREEP_DISTANCE * (0.5f - 0.5f * Mth.cos((creepProgress + p.phase()) * Mth.TWO_PI));
        float wave = 0.65f + 0.35f * (float) Math.sin(along * 0.3 - time * 3.5);
        float y = (float) (p.y() + LIFT - cam.y);
        int k = 0;
        for (Strip strip : STRIPS) {
            for (int side = 0; side < 2; side++, k += CORNER_SIZE) {
                float distance = strip.distances[side] - shift;
                double x = p.x() + p.nx() * distance;
                double z = p.z() + p.nz() * distance;
                out[k] = (float) (x - cam.x);
                out[k + 1] = y;
                out[k + 2] = (float) (z - cam.z);
                out[k + ALPHA] = Mth.clamp(strip.alphas[side] * wave, 0f, 1f);
                if (strip.colour != null) System.arraycopy(strip.colour, 0, out, k + RED, 3);
                else addRainbow(out, k, x, z);
            }
        }
    }

    private void addRainbow(float[] out, int k, double x, double z) {
        double hue = time * 0.04 + x * 0.035 + z * 0.025 + 0.12 * Math.sin(time * 0.8 + x * 0.21 - z * 0.17);
        int rgb = Mth.hsvToRgb(Mth.frac((float) hue), 0.8f, 1f);
        out[k + RED] = (rgb >> 16 & 255) / 255f;
        out[k + GREEN] = (rgb >> 8 & 255) / 255f;
        out[k + BLUE] = (rgb & 255) / 255f;
        float shimmer = 0.8f + 0.2f * Mth.sin((float) (time * 2.2 + (x + z) * 0.45));
        out[k + ALPHA] *= shimmer;
    }

    private void addStrips(float[] from, float[] to) {
        for (int inner = 0; inner < from.length; inner += 2 * CORNER_SIZE) {
            int outer = inner + CORNER_SIZE;
            addVertex(from, inner);
            addVertex(to, inner);
            addVertex(to, outer);
            addVertex(from, outer);
        }
    }

    private void addVertex(float[] corners, int k) {
        buffer.addVertex(corners[k], corners[k + 1], corners[k + 2])
                .setColor(corners[k + RED], corners[k + GREEN], corners[k + BLUE], corners[k + ALPHA]);
    }
}
