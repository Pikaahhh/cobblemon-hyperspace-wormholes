package dev.hyperspacewormholes.wormholes.client.cinematic;

import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.hyperspacewormholes.wormholes.client.AfterShaders;
import dev.hyperspacewormholes.wormholes.client.render.*;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.renderer.*;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

final class GlowQuads {
    final Vec3 cam;
    private final Vec3 right;
    private final Vec3 up;
    private final RenderType type = WarpRenderTypes.additive(WarpTextures.GLOW);
    private final MultiBufferSource.BufferSource buffers = AfterShaders.getBuffers();
    private final VertexConsumer buffer = buffers.getBuffer(type);

    GlowQuads(WorldRenderContext context) {
        cam = context.camera().getPosition();
        right = new Vec3(context.camera().rotation().transform(new Vector3f(1, 0, 0)));
        up = new Vec3(context.camera().rotation().transform(new Vector3f(0, 1, 0)));
    }

    Vec3 toScreenPlane(double x, double y) {
        return right.scale(x).add(up.scale(y));
    }

    private void addVertex(Vec3 pos, float u, float v, float r, float g, float b, float alpha) {
        buffer.addVertex((float) (pos.x - cam.x), (float) (pos.y - cam.y), (float) (pos.z - cam.z))
                .setUv(u, v)
                .setColor(r, g, b, alpha);
    }

    // Every corner is the bright middle of the glow texture, which makes it one plain colour
    void addQuad(Vec3 a, Vec3 b, Vec3 c, Vec3 d, float red, float green, float blue,
                 float alphaA, float alphaB, float alphaC, float alphaD) {
        addVertex(a, 0.5f, 0.5f, red, green, blue, alphaA);
        addVertex(b, 0.5f, 0.5f, red, green, blue, alphaB);
        addVertex(c, 0.5f, 0.5f, red, green, blue, alphaC);
        addVertex(d, 0.5f, 0.5f, red, green, blue, alphaD);
    }

    private void addTexturedQuad(Vec3 pos, Vec3 across, Vec3 along, float r, float g, float b, float alpha) {
        addVertex(pos.subtract(across).subtract(along), 0, 1, r, g, b, alpha);
        addVertex(pos.add(across).subtract(along), 1, 1, r, g, b, alpha);
        addVertex(pos.add(across).add(along), 1, 0, r, g, b, alpha);
        addVertex(pos.subtract(across).add(along), 0, 0, r, g, b, alpha);
    }

    void addSprite(Vec3 pos, double size, float r, float g, float b, float alpha) {
        addTexturedQuad(pos, right.scale(size), up.scale(size), r, g, b, alpha);
    }

    void addStretchedSprite(Vec3 pos, Vec3 axis, double along, double across, float r, float g, float b, float alpha) {
        Vec3 side = axis.cross(pos.subtract(cam));
        if (side.lengthSqr() < 1e-8) side = right;
        else side = side.normalize();
        addTexturedQuad(pos, side.scale(across * axis.length()), axis.scale(along), r, g, b, alpha);
    }

    void addRay(Vec3 from, Vec3 to, double width, float r, float g, float b, float alpha) {
        Vec3 side = to.subtract(from).cross(from.subtract(cam));
        if (side.lengthSqr() < 1e-10) return;
        side = side.normalize().scale(width);
        addQuad(from.add(side), from.subtract(side), to, to, r, g, b, alpha, alpha, 0, 0);
    }

    void addRibbon(Vec3[] trail, double width, boolean thinsOut, float r, float g, float b, float alpha) {
        for (int i = 0; i < trail.length - 1; i++) {
            Vec3 from = trail[i];
            Vec3 to = trail[i + 1];
            Vec3 side = to.subtract(from).cross(from.subtract(cam));
            if (side.lengthSqr() < 1e-10) continue;
            side = side.normalize();

            float fromStrength = getRibbonStrength(trail, i, thinsOut);
            float toStrength = getRibbonStrength(trail, i + 1, thinsOut);
            Vec3 fromSide = side.scale(getRibbonWidth(width, fromStrength, thinsOut));
            Vec3 toSide = side.scale(getRibbonWidth(width, toStrength, thinsOut));
            float fromAlpha = alpha * fromStrength;
            float toAlpha = alpha * toStrength;
            addQuad(from.add(fromSide), from.subtract(fromSide), to.subtract(toSide), to.add(toSide), r, g, b,
                    fromAlpha, fromAlpha, toAlpha, toAlpha);
        }
    }

    private static float getRibbonStrength(Vec3[] trail, int i, boolean thinsOut) {
        float left = 1 - i / (float) (trail.length - 1);
        if (thinsOut) return left;
        return (float) Math.sin(Math.PI * left);
    }

    private static double getRibbonWidth(double width, float strength, boolean thinsOut) {
        if (thinsOut) return width * strength;
        return width * (0.3 + 0.7 * strength);
    }

    void draw() {
        buffers.endBatch(type);
    }
}
