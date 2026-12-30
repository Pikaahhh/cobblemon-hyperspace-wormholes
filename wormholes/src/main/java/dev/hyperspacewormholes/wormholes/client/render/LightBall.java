package dev.hyperspacewormholes.wormholes.client.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import dev.hyperspacewormholes.wormholes.Wormholes;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

final class LightBall {
    private record Shell(float size, float light, int spinsPerLoop) {}

    private static final ResourceLocation CUBE = Wormholes.id("textures/effect/burns_sky/ball_cube.png");
    private static final ResourceLocation GLOW = Wormholes.id("textures/effect/burns_sky/glow.png");
    private static final Shell[] SHELLS = {
            new Shell(0.42f, 1f, 1),
            new Shell(0.62f, 0.9f, -2),
            new Shell(0.8f, 0.55f, 1),
            new Shell(0.95f, 0.3f, -1),
            new Shell(1.08f, 0.12f, -1)};
    private static final Shell CORE = SHELLS[0];
    private static final Shell OUTSIDE = SHELLS[SHELLS.length - 1];
    private static final int[][] FACES = {{0, 1, 3, 2}, {4, 5, 7, 6}, {0, 1, 5, 4}, {2, 3, 7, 6}, {0, 2, 6, 4}, {1, 3, 7, 5}};
    private static final float[] LIME = {120 / 255f, 1f, 0};
    private static final float[] CHARTREUSE = {189 / 255f, 1f, 0};
    private static final float HALO_SIZE = 1.9f;
    private static final float INNER_HALO_SIZE = 1.25f;
    private static final float TILT = 0.35f;

    private final float x;
    private final float y;
    private final float radius;

    LightBall(float x, float y, float radius) {
        this.x = x;
        this.y = y;
        this.radius = radius;
    }

    static float getOuterRadius(float radius) {
        return radius * OUTSIDE.size;
    }

    void draw(Matrix4f pose, float time) {
        float pulse = 0.85f + 0.15f * ModeStage.getWave(time, 3, 0.5f);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.disableDepthTest();
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);

        Draw.setBlending(true);
        RenderSystem.setShaderTexture(0, GLOW);
        BufferBuilder glow = Draw.beginQuads();
        Draw.addSquare(glow, pose, x, y, 0, getOuterRadius(radius) * HALO_SIZE, LIME, 0.22f * pulse);
        Draw.addSquare(glow, pose, x, y, 0, getOuterRadius(radius) * INNER_HALO_SIZE, CHARTREUSE, 0.55f * pulse);
        Draw.endQuads(glow);

        Draw.setBlending(false);
        RenderSystem.setShaderTexture(0, CUBE);
        BufferBuilder core = Draw.beginQuads();
        addCube(core, pose, CORE, time, 0, Draw.WHITE, 1);
        Draw.endQuads(core);

        Draw.setBlending(true);
        BufferBuilder shells = Draw.beginQuads();
        int animationFrame = Math.floorMod(Mth.floor(time * 20 / 3), 4);
        for (int i = 1; i < SHELLS.length - 1; i++) {
            addCube(shells, pose, SHELLS[i], time, 4 * i + animationFrame, Draw.WHITE, SHELLS[i].light * pulse);
        }
        addCube(shells, pose, OUTSIDE, time, 1, LIME, OUTSIDE.light * pulse);
        Draw.endQuads(shells);

        Draw.setBlending(false);
        RenderSystem.disableBlend();
        RenderSystem.enableDepthTest();
        RenderSystem.enableCull();
    }

    private void addCube(BufferBuilder out, Matrix4f pose, Shell shell, float time, int tile, float[] colour, float alpha) {
        float half = radius * shell.size;
        float spin = Mth.TWO_PI * shell.spinsPerLoop * time / ModeStage.LOOP_SECONDS;
        float cos = Mth.cos(spin);
        float sin = Mth.sin(spin);
        float tiltCos = Mth.cos(TILT);
        float tiltSin = Mth.sin(TILT);
        float[][] corners = new float[8][2];
        for (int i = 0; i < 8; i++) {
            float cornerX = (i & 1) == 0 ? -half : half;
            float cornerY = (i & 2) == 0 ? -half : half;
            float cornerZ = (i & 4) == 0 ? -half : half;
            corners[i][0] = x + (cornerX * cos + cornerZ * sin);
            corners[i][1] = y - (cornerY * tiltCos - (-cornerX * sin + cornerZ * cos) * tiltSin);
        }

        float u0 = (tile % 4) / 4f;
        float v0 = (tile / 4) / 4f;
        float u1 = u0 + 0.25f;
        float v1 = v0 + 0.25f;
        for (int[] face : FACES) {
            addCorner(out, pose, corners[face[0]], u0, v1, colour, alpha);
            addCorner(out, pose, corners[face[1]], u1, v1, colour, alpha);
            addCorner(out, pose, corners[face[2]], u1, v0, colour, alpha);
            addCorner(out, pose, corners[face[3]], u0, v0, colour, alpha);
        }
    }

    private static void addCorner(BufferBuilder out, Matrix4f pose, float[] corner, float u, float v,
                                  float[] colour, float alpha) {
        Draw.addVertex(out, pose, corner[0], corner[1], 0, u, v, colour, alpha);
    }
}
