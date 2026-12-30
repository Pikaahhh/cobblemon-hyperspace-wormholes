package dev.hyperspacewormholes.wormholes.client.burnssky;

import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.hyperspacewormholes.wormholes.Wormholes;
import dev.hyperspacewormholes.wormholes.client.render.*;
import java.util.*;
import java.util.stream.IntStream;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

public final class EffectDrawer {
    static final ResourceLocation GLOW = getTexture("glow"), GLOW_BANDS = getTexture("glow_bands");
    static final ResourceLocation STRIP = getTexture("strip");
    static final int[] WHITE = {255, 255, 255};
    static final int[] PALE_YELLOW = {255, 255, 153};
    static final int[] GOLD = {255, 225, 70};
    static final int[] LIME = {120, 255, 0};
    static final float[] WHOLE = {0, 0, 1, 1};
    static final float[][] CORNERS = {{-1, -1}, {1, -1}, {1, 1}, {-1, 1}};
    static final int SEGMENTS = 64;
    static final float[] COS = Draw.buildTable(SEGMENTS + 1, k -> Math.cos(Math.PI * 2 * k / SEGMENTS));
    static final float[] SIN = Draw.buildTable(SEGMENTS + 1, k -> Math.sin(Math.PI * 2 * k / SEGMENTS));
    private static final double ABOVE_FLOOR = 0.05;
    private static final float WALL_MIN_CLOSENESS = 0.3f;

    final Matrix4f view;
    final Matrix4f projection;
    final Vec3 camera;
    private final OwnPass pass;
    private final Vector3f right, up;

    record Atlas(ResourceLocation texture, int cols, int rows) {
        float[] getUv(int frame) {
            float w = 1f / cols, h = 1f / rows;
            int column = frame % cols;
            int row = frame / cols;
            return new float[]{column * w, row * h, (column + 1) * w, (row + 1) * h};
        }

        float[] getLoopingUv(int frame) {
            return getUv(Math.floorMod(frame, cols * rows));
        }
    }

    record Sprite(Vec3 pos, float half, int frame, float[] colour) {}

    // Lean is how much further out the top is and repeats is how often the texture goes around
    record Wall(double radius, double lean, double height, float turn, int repeats) {}

    public EffectDrawer(OwnPass pass, Matrix4f view, Matrix4f projection, Vec3 camera) {
        this.pass = pass;
        this.view = view;
        this.projection = projection;
        this.camera = camera;
        right = new Vector3f(view.m00(), view.m10(), view.m20()).normalize();
        up = new Vector3f(view.m01(), view.m11(), view.m21()).normalize();
    }

    static ResourceLocation getTexture(String name) {
        return Wormholes.id("textures/effect/burns_sky/" + name + ".png");
    }

    static ResourceLocation[] getParticleFrames(String prefix, int count) {
        return IntStream.range(0, count)
                .mapToObj(i -> ResourceLocation.withDefaultNamespace("textures/particle/" + prefix + i + ".png"))
                .toArray(ResourceLocation[]::new);
    }

    VertexConsumer begin(ResourceLocation texture) {
        return begin(texture, WarpRenderTypes.BurnsSky.LIGHT, view, false);
    }

    VertexConsumer beginRepeating(ResourceLocation texture) {
        return begin(texture, WarpRenderTypes.BurnsSky.LIGHT, view, true);
    }

    VertexConsumer begin(ResourceLocation texture, WarpRenderTypes.BurnsSky blend, Matrix4f modelView, boolean repeats) {
        return pass.begin(blend.getType(texture, repeats), modelView);
    }

    VertexConsumer begin(RenderType type, Matrix4f modelView) {
        return pass.begin(type, modelView);
    }

    void drawSprites(ResourceLocation[] frames, List<Sprite> sprites) {
        sprites.sort(Comparator.comparingInt(Sprite::frame));
        VertexConsumer out = null;
        int frame = -1;
        for (Sprite sprite : sprites) {
            if (sprite.frame != frame) {
                frame = sprite.frame;
                out = begin(frames[frame]);
            }
            addGlow(out, sprite.pos, sprite.half, sprite.colour);
        }
    }

    void addGlow(VertexConsumer out, Vec3 at, double half, float[] colour) {
        addBillboard(out, at, (float) half, (float) half, 0f, WHOLE, colour);
    }

    void addBillboard(VertexConsumer out, Vec3 at, float halfW, float halfH, float angle, float[] uv, float[] colour) {
        float cos = (float) Math.cos(angle), sin = (float) Math.sin(angle);
        Vector3f x = new Vector3f(right).mul(cos * halfW).add(new Vector3f(up).mul(sin * halfW));
        Vector3f y = new Vector3f(up).mul(cos * halfH).sub(new Vector3f(right).mul(sin * halfH));
        addQuad(out, toCameraPos(at), x, y, uv, colour);
    }

    void addOnFloor(VertexConsumer out, Vec3 feet, double half, float[] uv, float[] colour) {
        addFlat(out, feet.add(0, ABOVE_FLOOR, 0), (float) half, uv, colour);
    }

    void addFlat(VertexConsumer out, Vec3 at, float half, float[] uv, float[] colour) {
        addQuad(out, toCameraPos(at), new Vector3f(half, 0, 0), new Vector3f(0, 0, -half), uv, colour);
    }

    static void addQuad(VertexConsumer out, Vector3f centre, Vector3f x, Vector3f y, float[] uv, float[] colour) {
        for (float[] corner : CORNERS) {
            float sx = corner[0], sy = corner[1];
            float u = sx < 0 ? uv[0] : uv[2];
            float v = sy < 0 ? uv[3] : uv[1];
            addVertex(out, centre.x + x.x * sx + y.x * sy, centre.y + x.y * sx + y.y * sy, centre.z + x.z * sx + y.z * sy,
                    u, v, colour, 1);
        }
    }

    void addRibbon(VertexConsumer out, Vec3 from, Vec3 to, float width, float v0, float v1, float[] colour) {
        Vector3f a = toCameraPos(from), b = toCameraPos(to);
        Vector3f side = new Vector3f(b).sub(a).cross(new Vector3f(a).add(b).mul(0.5f));
        if (side.lengthSquared() < 1e-10f) return;
        side.normalize().mul(width);
        addVertex(out, a.x - side.x, a.y - side.y, a.z - side.z, 0, v0, colour, 1);
        addVertex(out, a.x + side.x, a.y + side.y, a.z + side.z, 1, v0, colour, 1);
        addVertex(out, b.x + side.x, b.y + side.y, b.z + side.z, 1, v1, colour, 1);
        addVertex(out, b.x - side.x, b.y - side.y, b.z - side.z, 0, v1, colour, 1);
    }

    void addWall(VertexConsumer out, Vec3 feet, Wall wall, float v0, float v1, float[] colour) {
        Vector3f at = toCameraPos(feet);
        float top = at.y + (float) wall.height;
        float bottomRadius = (float) Math.max(0, wall.radius);
        float topRadius = bottomRadius + (float) wall.lean;
        float rise = Math.max(0, Math.max(at.y, -top));
        float du = (float) wall.repeats / SEGMENTS;
        float prev = getCloseness(at, 0, bottomRadius, rise);
        for (int i = 0; i < SEGMENTS; i++) {
            float next = getCloseness(at, i + 1, bottomRadius, rise);
            float u0 = wall.turn + i * du, u1 = u0 + du;
            addRim(out, at, i, bottomRadius, at.y, u0, v1, colour, prev);
            addRim(out, at, i + 1, bottomRadius, at.y, u1, v1, colour, next);
            addRim(out, at, i + 1, topRadius, top, u1, v0, colour, next);
            addRim(out, at, i, topRadius, top, u0, v0, colour, prev);
            prev = next;
        }
    }

    private static float getCloseness(Vector3f at, int i, float radius, float rise) {
        float x = at.x + COS[i] * radius;
        float z = at.z + SIN[i] * radius;
        float distance = (float) Math.sqrt(x * x + z * z + rise * rise);
        return Mth.clamp((distance - 1) / 6, WALL_MIN_CLOSENESS, 1);
    }

    void addFloorRing(VertexConsumer out, Vec3 feet, double inner, double outer, float turn, int repeats, float[] colour) {
        Vector3f at = toCameraPos(feet.add(0, ABOVE_FLOOR, 0));
        float innerRadius = (float) Math.max(0, inner);
        float outerRadius = (float) outer;
        float du = (float) repeats / SEGMENTS;
        for (int i = 0; i < SEGMENTS; i++) {
            float u0 = turn + i * du, u1 = u0 + du;
            addRim(out, at, i, innerRadius, at.y, u0, 0, colour, 1);
            addRim(out, at, i + 1, innerRadius, at.y, u1, 0, colour, 1);
            addRim(out, at, i + 1, outerRadius, at.y, u1, 1, colour, 1);
            addRim(out, at, i, outerRadius, at.y, u0, 1, colour, 1);
        }
    }

    private static void addRim(VertexConsumer out, Vector3f at, int i, float radius, float y, float u, float v,
                               float[] colour, float fade) {
        addVertex(out, at.x + COS[i] * radius, y, at.z + SIN[i] * radius, u, v, colour, fade);
    }

    static void addVertex(VertexConsumer out, float x, float y, float z, float u, float v, float[] colour, float fade) {
        out.addVertex(x, y, z).setUv(u, v).setColor(colour[0] * fade, colour[1] * fade, colour[2] * fade, colour[3] * fade);
    }

    Vector3f toCameraPos(Vec3 at) {
        return new Vector3f((float) (at.x - camera.x), (float) (at.y - camera.y), (float) (at.z - camera.z));
    }

    float fadeNear(Vec3 at, double radius) {
        return clamp((toCameraPos(at).length() - radius - 2) / 4);
    }

    static Vec3 move(Vec3 from, Vector3f dir, double distance) {
        return from.add(dir.x * distance, dir.y * distance, dir.z * distance);
    }

    static Vec3 moveAround(Vec3 feet, double angle, double radius, double up) {
        return feet.add(Math.cos(angle) * radius, up, Math.sin(angle) * radius);
    }

    static float clamp(double v) {
        return (float) Mth.clamp(v, 0, 1);
    }

    // Without alpha it only adds light. With some it covers what's behind it too
    static float[] toTint(int[] colour, float brightness, float alpha) {
        return new float[]{colour[0] / 255f * brightness, colour[1] / 255f * brightness, colour[2] / 255f * brightness, alpha};
    }

    static float[] toLight(int[] colour, float brightness) {
        return toTint(colour, brightness, 0f);
    }

    static int[] getColour(int[][] keys, double t) {
        return keys[Mth.clamp((int) (t * keys.length), 0, keys.length - 1)];
    }
}
