package dev.hyperspacewormholes.wormholes.client.render;

import com.mojang.blaze3d.vertex.BufferBuilder;
import dev.hyperspacewormholes.wormholes.client.RideOpening;
import dev.hyperspacewormholes.wormholes.client.render.OpeningCone.Wrap;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

// The start of a ride, a long corridor up to the mouth of the tunnel and the first bit of tunnel behind it.
// Works in the game's own units and frames like RideOpening, render scales it all down to blocks
final class RideOpeningRenderer {
    record Fade(float from, float to) {
        float at(float frame) {
            return Draw.smooth(from, to, frame);
        }
    }

    static final Fade MOUTH_GETS_NEAR = new Fade(160, 187);
    private static final Fade WALL_STRETCHES = new Fade(84, 100);
    private static final Fade RAYS_IN = new Fade(92, 124);
    private static final Fade BANDS_OUT = new Fade(112, 136);
    private static final Fade RUSH_OUT = new Fade(176, 190);
    static final float WALL_SHARE = 0.985f;
    static final float[] PALE = {0.92f, 0.94f, 1f};
    private static final float[] WALL_LIGHT = {0.94f, 0.94f, 0.94f};
    private static final float[] INDIGO = {0.10f, 0.08f, 0.26f};
    private static final float BEHIND = 6f;
    private static final float ROOM_AT_END = 5000f;
    private static final float BAND_DRIFT = 0.0015f;
    private static final float CURTAIN_DRIFT = 0.0008f;
    private static final float GLITTER_DRIFT = 0.0012f;
    private static final float RUSH_SPEED = -0.0000045f;
    private static final float SHADE = 0.22f;

    final OpeningCone cone;
    final float frame;
    final float eyeZ;
    final float eyeRadius;
    final float behind;
    final float rays;
    final float near;

    private RideOpeningRenderer(Matrix4f pose, float frame, float mouth, float size, float eyeZ) {
        this.frame = frame;
        this.eyeZ = eyeZ;
        float length = RideOpening.getNearEndZ(frame) - mouth;
        float slope = (RideOpening.NEAR_RADIUS - RideOpening.MOUTH_RADIUS) * size;
        cone = new OpeningCone(pose, mouth, length, RideOpening.MOUTH_RADIUS * size, slope);
        eyeRadius = cone.getRadius(eyeZ);
        behind = eyeZ - BEHIND * eyeRadius;
        rays = RAYS_IN.at(frame);
        near = MOUTH_GETS_NEAR.at(frame);
    }

    static void render(Matrix4f view, float camX, float camY, float camZ, float unit, float depthFar, float frame) {
        float mouth = RideOpening.getMouthZ(frame);
        float size = RideOpening.getScale(frame);
        float eyeZ = camZ / unit;
        if (mouth + OpeningTail.LENGTH <= eyeZ) return;

        float reach = mouth + OpeningTail.LENGTH + ROOM_AT_END - eyeZ;
        float shrink = Math.min(1f, depthFar * 0.8f / (reach * unit));
        Matrix4f pose = new Matrix4f(view).scale(unit * shrink).translate(-camX / unit, -camY / unit, -eyeZ);
        new OpeningTail(pose, frame, mouth, size).draw();
        if (mouth > eyeZ) new RideOpeningRenderer(pose, frame, mouth, size, eyeZ).drawCorridor();
    }

    private void drawCorridor() {
        drawWall();
        drawBands();
        drawCurtains();
        drawSparkles();
        drawMouthShade();
        OpeningLights lights = new OpeningLights(this);
        lights.draw();
        lights.drawStreaks();
    }

    private void drawWall() {
        float stretched = WALL_STRETCHES.at(frame);
        float mouth = cone.mouth();
        if (stretched < 1) cone.drawLayer(WarpTextures.WALL, false, behind, mouth, 1f, 0f, WALL_LIGHT, 1f);
        if (stretched > 0) cone.drawLayer(WarpTextures.RUSH_WALL, false, behind, mouth, 1f, 0f, WALL_LIGHT, stretched);
    }

    private void drawBands() {
        float alpha = 1f - BANDS_OUT.at(frame);
        if (alpha <= 0) return;
        float wraps = OpeningCone.ROWS / 20f;
        float shift = -frame * BAND_DRIFT;
        float v0 = cone.getRow(behind, shift, wraps);
        float v1 = cone.getRow(cone.mouth(), shift, wraps);
        BufferBuilder out = TunnelRenderer.beginTextured(WarpTextures.BANDS, true);
        cone.addPiece(out, behind, cone.mouth(), WALL_SHARE, 0f, 0.5f, v0, v1, PALE, 0.34f * alpha);
        Draw.endQuads(out);
    }

    private void drawCurtains() {
        BufferBuilder out = TunnelRenderer.beginTextured(WarpTextures.CURTAINS, true);
        Wrap wrap = new Wrap(0.99f, 0, OpeningCone.snapToPixel(frame * CURTAIN_DRIFT), OpeningCone.ROWS / 64f);
        float from = behind;
        for (int i = 0; i < 3; i++) {
            if (from >= cone.mouth()) break;
            float light = Mth.lerp(rays, 0.4f, 0.1f) * (1 - 0.33f * i);
            if (light < 0.07f) break;
            float to = Math.min(cone.mouth(), eyeZ + eyeRadius * (3f + 4f * i));
            cone.addPixels(out, from, to, wrap, PALE, light);
            from = to;
        }
        Draw.endQuads(out);
    }

    private void drawSparkles() {
        float mouth = cone.mouth();
        float glitter = 0.6f * (1 - rays);
        if (glitter > 0) {
            float middle = Math.min(mouth, eyeZ + 2f * eyeRadius);
            float far = Math.min(mouth, eyeZ + 5f * eyeRadius);
            Wrap wrap = new Wrap(0.9f, 0, OpeningCone.snapToPixel(frame * GLITTER_DRIFT), 1f);
            BufferBuilder out = TunnelRenderer.beginTextured(WarpTextures.SPARKLES, true);
            cone.addPixels(out, behind, middle, wrap, Draw.WHITE, glitter);
            cone.addPixels(out, middle, far, wrap, Draw.WHITE, glitter * 0.5f);
            Draw.endQuads(out);
        }

        float rush = rays * (1 - RUSH_OUT.at(frame));
        if (rush > 0) {
            float far = mouth - 0.1f * (mouth - eyeZ);
            float shift = RUSH_SPEED * OpeningLights.getExtraTravel(frame);
            cone.drawLayer(WarpTextures.SPARKLES, true, behind, far, 0.97f, shift, Draw.WHITE, 0.45f * rush);
        }
    }

    private void drawMouthShade() {
        float mouth = cone.mouth();
        float radius = cone.mouthRadius();
        BufferBuilder out = TunnelRenderer.beginTextured(WarpTextures.STAR, false);
        cone.addRing(out, mouth - 1.4f * radius, mouth - 0.95f * radius, 1f, INDIGO, SHADE * near / 3f);
        cone.addRing(out, mouth - 0.95f * radius, mouth - 0.5f * radius, 1f, INDIGO, SHADE * near * 2 / 3f);
        cone.addRing(out, mouth - 0.5f * radius, mouth, 1f, INDIGO, SHADE * near);
        Draw.endQuads(out);
    }
}
