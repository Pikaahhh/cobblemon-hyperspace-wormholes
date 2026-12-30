package dev.hyperspacewormholes.wormholes.client.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.lwjgl.opengl.GL11;

final class ModeSide {
    private record Backdrop(float[] middle, float[] smoke, float[] cloud, float[] farCloud, float stars) {}

    static final float[] BLUE = {0.55f, 0.78f, 1f};
    static final float[] GOLD = {1f, 0.8f, 0.34f};
    private static final float[] STARS = {0.8f, 0.88f, 1f};
    private static final float[] BLUE_STREAK = {0.78f, 0.9f, 1f};
    private static final float[] BAND = {0.02f, 0.02f, 0.035f};
    private static final float[] BLACK = {0, 0, 0};
    private static final Backdrop SPACE = new Backdrop(
            new float[]{0.008f, 0.008f, 0.026f},
            new float[]{0.143f, 0.143f, 0.43f},
            new float[]{0.09f, 0.13f, 0.44f},
            new float[]{0.09f * 1.6f, 0.13f * 1.6f, 0.44f * 1.6f}, 0.5f);
    private static final Backdrop CITY = new Backdrop(
            new float[]{0.024f, 0.016f, 0.016f},
            new float[]{0.22f, 0.16f, 0.07f},
            new float[]{0.24f, 0.17f, 0.05f},
            new float[]{0.24f * 1.6f, 0.17f * 1.6f, 0.05f * 1.6f}, 0.35f);
    private static final float DIM_ALPHA = 0.5f;
    private static final float BAND_ALPHA = 0.82f;
    private static final int BAND_STEPS = 3;
    private static final float MASK_Z = 1000;
    private static final int MOTES = 14;
    private static final int MOTE_SIZE = 5;
    private static final int SPECKS = 9;
    private static final int STREAKS = 22;

    private final ModeStage stage;
    private final boolean left;
    private final Backdrop backdrop;
    private final float[] colour;
    private float grey;

    ModeSide(ModeStage stage, boolean left) {
        this.stage = stage;
        this.left = left;
        backdrop = left ? SPACE : CITY;
        colour = left ? BLUE : GOLD;
    }

    void updateGrey(boolean isPicked, float follow) {
        float target = isPicked ? 0 : 1;
        grey += (target - grey) * follow;
    }

    boolean isGrey() {
        return StageQuads.isVisible(grey);
    }

    private int getRowStart(int row) {
        if (left) return 0;
        return stage.bolt.getMiddle(row);
    }

    private int getRowEnd(int row) {
        if (left) return stage.bolt.getMiddle(row);
        return stage.width;
    }

    void drawBackground(float time) {
        float pixel = Math.max(1, Math.round(stage.height / 90f));
        float rise = time / ModeStage.LOOP_SECONDS;
        float drift = left ? rise : -rise;
        float shiftX = -stage.lookX * 2;
        float shiftY = -stage.lookY * 1.5f;
        float starSize = 64 * pixel;
        float smokeWidth = 192 * pixel;
        float smokeHeight = 128 * pixel;
        float cloudSize = 128 * pixel;
        float farCloudSize = 256 * pixel;

        drawRows(WarpTextures.PLAIN, false, 0, 0, 1, 1, backdrop.middle, 1f);
        drawRows(WarpTextures.STARFIELD, true, drift + shiftX / starSize, shiftY / starSize,
                starSize, starSize, STARS, backdrop.stars);
        drawRows(WarpTextures.TUNNEL_SMOKE, false, drift + 2 * shiftX / smokeWidth, 2 * shiftY / smokeHeight,
                smokeWidth, smokeHeight, backdrop.smoke, 0.85f);
        drawRows(WarpTextures.CLOUD, true, 2 * drift + 3 * shiftX / cloudSize, rise + 3 * shiftY / cloudSize,
                cloudSize, cloudSize, backdrop.cloud, 0.8f);
        drawRows(WarpTextures.CLOUD, true, 3 * drift + 6 * shiftX / farCloudSize + 0.5f, -rise + 6 * shiftY / farCloudSize,
                farCloudSize, farCloudSize, backdrop.farCloud, 0.35f);
    }

    private void drawRows(ResourceLocation texture, boolean additive, float u, float v, float tileWidth, float tileHeight,
                          float[] colour, float alpha) {
        BufferBuilder out = StageQuads.beginTextured(texture, additive);
        for (int row = 0; row < stage.height; row++) {
            int x0 = getRowStart(row);
            int x1 = getRowEnd(row);
            if (x1 <= x0) continue;
            stage.quads.addTextured(out, x0, row, x1, row + 1, u + x0 / tileWidth, v + row / tileHeight,
                    u + x1 / tileWidth, v + (row + 1) / tileHeight, colour, alpha);
        }
        StageQuads.endTextured(out);
    }

    private static float roll(int i, int slot) {
        int n = i * 73856093 ^ slot * 19349663;
        n = (n ^ (n >>> 13)) * 0x5bd1e995;
        n ^= n >>> 15;
        return (n & 0xFFFFFF) / (float) 0x1000000;
    }

    void drawMotes(float time) {
        BufferBuilder out = StageQuads.beginTextured(WarpTextures.STAR, true);
        for (int i = 0; i < MOTES; i++) {
            int seed = left ? i : i + 100;
            float along = Mth.frac(roll(seed, 1) + (1 + i % 2) * time / ModeStage.LOOP_SECONDS);
            float down = Mth.frac(roll(seed, 2) + 0.03f * ModeStage.getWave(time, 1 + i % 3, roll(seed, 3) * Mth.TWO_PI));
            float across = left ? along * 0.5f : 0.5f + (1 - along) * 0.5f;
            int x = Math.round(across * stage.width) - 2;
            int y = Math.round(down * (stage.height - MOTE_SIZE));
            float nearBolt = Mth.clamp(getGapToBolt(x, y + 2, MOTE_SIZE) / 10f, 0, 1);
            float alpha = Mth.sin(along * Mth.PI) * nearBolt * (0.35f + 0.25f * roll(seed, 4));
            if (alpha <= 0.01f) continue;
            stage.quads.addTextured(out, x, y, x + MOTE_SIZE, y + MOTE_SIZE, 0, 0, 1, 1, colour, alpha);
        }
        StageQuads.endTextured(out);
    }

    private float getGapToBolt(int x, int y, int size) {
        int middle = stage.bolt.getMiddle(stage.bolt.clampRow(y));
        if (left) return middle - (x + size);
        return x - middle;
    }

    // Fills in the depth on the other side of the bolt. Nothing drawn after it shows up there
    void maskOtherSide() {
        RenderSystem.colorMask(false, false, false, false);
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_ALWAYS);
        RenderSystem.depthMask(true);
        RenderSystem.setShader(GameRenderer::getPositionShader);
        BufferBuilder out = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
        for (int row = 0; row < stage.height; row++) {
            int x0 = left ? stage.bolt.getMiddle(row) + ModeBolt.MARGIN : 0;
            int x1 = left ? stage.width : stage.bolt.getMiddle(row) - ModeBolt.MARGIN;
            if (x1 <= x0) continue;
            out.addVertex(stage.quads.pose, x0, row, MASK_Z);
            out.addVertex(stage.quads.pose, x0, row + 1, MASK_Z);
            out.addVertex(stage.quads.pose, x1, row + 1, MASK_Z);
            out.addVertex(stage.quads.pose, x1, row, MASK_Z);
        }
        Draw.endQuads(out);
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.colorMask(true, true, true, true);
    }

    void addStreaks(BufferBuilder out, float time) {
        int first = left ? 0 : STREAKS;
        for (int i = first; i < first + STREAKS; i++) {
            float along = Mth.frac(roll(i, 81) + (2 + i % 3) * time / ModeStage.LOOP_SECONDS);
            int row = stage.bolt.clampRow((int) ((0.1f + 0.75f * roll(i, 82)) * stage.height));
            int middle = stage.bolt.getMiddle(row);
            int length = 6 + Math.round(roll(i, 83) * 26 * (0.4f + along));
            float alpha = Mth.sin(along * Mth.PI) * (0.25f + 0.3f * roll(i, 84));
            float start = stage.width * (left ? 0.22f : 0.78f);
            int x = Math.round(Mth.lerp(along * along, start, middle));
            if (left) stage.quads.addFill(out, Math.min(x, middle - 2) - length, row, length, 1, BLUE_STREAK, alpha);
            else stage.quads.addFill(out, Math.max(x, middle + 3), row, length, 1, getPrismColour(i), alpha);
        }
    }

    private static float[] getPrismColour(int i) {
        if (i % 5 != 0) return GOLD;
        return Draw.toRgb(Mth.hsvToRgb(roll(i, 85), 0.55f, 1f));
    }

    void addSpecks(BufferBuilder out, float time) {
        int first = left ? 0 : SPECKS;
        for (int i = first; i < first + SPECKS; i++) {
            float along = Mth.frac(roll(i, 91) + (2 + i % 2) * time / ModeStage.LOOP_SECONDS);
            int size = 2 + (int) (roll(i, 92) * 2);
            float across = left ? along * 0.5f : 1 - along * 0.5f;
            float bob = 6 * ModeStage.getWave(time, 1 + i % 2, roll(i, 94) * Mth.TWO_PI);
            int x = Math.round(across * stage.width - stage.lookX * 8);
            int y = Math.round((0.05f + 0.9f * roll(i, 93)) * stage.height - stage.lookY * 6 + bob);
            float nearBolt = Mth.clamp(getGapToBolt(x, y, size) / 12f, 0, 1);
            stage.quads.addFill(out, x, y, size, size, colour, Mth.sin(along * Mth.PI) * nearBolt * 0.45f);
        }
    }

    void drawBand() {
        int top = ModeStage.getBandTop(stage.height);
        int end = Mth.clamp(stage.bandEnd, top + 8, stage.height);
        BufferBuilder out = StageQuads.beginFills(false);
        for (int row = Math.max(0, top); row < end; row++) {
            int step = Math.min(BAND_STEPS, Math.min(row - top, end - 1 - row) / 2);
            addRowFill(out, row, BAND, BAND_ALPHA * (step + 1) / (BAND_STEPS + 1));
        }
        StageQuads.endFills(out);
    }

    void addGreyRows(BufferBuilder out, float uScale, float vScale) {
        for (int row = 0; row < stage.height; row++) {
            int x0 = getRowStart(row);
            int x1 = getRowEnd(row);
            if (x1 <= x0) continue;
            stage.quads.addTextured(out, x0, row, x1, row + 1, x0 * uScale, 1 - row * vScale, x1 * uScale,
                    1 - (row + 1) * vScale, Draw.WHITE, grey);
        }
    }

    void drawShade() {
        float alpha = grey * DIM_ALPHA;
        if (!StageQuads.isVisible(alpha)) return;
        BufferBuilder out = StageQuads.beginFills(false);
        for (int row = 0; row < stage.height; row++) {
            addRowFill(out, row, BLACK, alpha);
        }
        StageQuads.endFills(out);
    }

    private void addRowFill(BufferBuilder out, int row, float[] colour, float alpha) {
        int start = getRowStart(row);
        stage.quads.addFill(out, start, row, getRowEnd(row) - start, 1, colour, alpha);
    }
}
