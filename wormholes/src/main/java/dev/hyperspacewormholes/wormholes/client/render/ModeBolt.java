package dev.hyperspacewormholes.wormholes.client.render;

import com.mojang.blaze3d.vertex.BufferBuilder;
import net.minecraft.util.Mth;

public final class ModeBolt {
    // Down is a share of the screen's height, and out is how far to the right of the middle
    private record Corner(float down, float out) {}

    static final int MARGIN = 3;
    private static final Corner[] CORNERS = {
            new Corner(0, 0.045f), new Corner(0.32f, -0.045f), new Corner(0.68f, 0.045f), new Corner(1, -0.045f)};
    private static final float PUSH_SHARE = 0.03f;
    private static final int WIDTH = 3;
    private static final int GLOW_STEP = 2;
    private static final float[] GLOW = {0.5f, 0.28f, 0.12f};

    private float push;
    private int[] middles = new int[0];

    public static float getMaxPush(int width) {
        return width * PUSH_SHARE;
    }

    public static int getLeftmost(int width, int height, float push, int fromRow, int toRow) {
        int leftmost = width;
        for (int row = Math.max(0, fromRow); row < Math.min(height, toRow); row++) {
            leftmost = Math.min(leftmost, getMiddle(width, height, push, row));
        }
        return leftmost;
    }

    public static int getRightmost(int width, int height, float push, int fromRow, int toRow) {
        int rightmost = 0;
        for (int row = Math.max(0, fromRow); row < Math.min(height, toRow); row++) {
            rightmost = Math.max(rightmost, getMiddle(width, height, push, row));
        }
        return rightmost;
    }

    private static int getMiddle(int width, int height, float push, int row) {
        float down = (row + 0.5f) / height;
        int next = 1;
        while (next < CORNERS.length - 1 && down > CORNERS[next].down) next++;
        Corner from = CORNERS[next - 1];
        Corner to = CORNERS[next];
        float along = Mth.clamp((down - from.down) / (to.down - from.down), 0, 1);
        return Math.round(width / 2f + push + Mth.lerp(along, from.out, to.out) * Math.min(height, width * 0.6f));
    }

    void update(int width, int height, boolean pushRight, float follow) {
        float target = pushRight ? getMaxPush(width) : -getMaxPush(width);
        push += (target - push) * follow;
        if (middles.length != height) middles = new int[height];
        for (int row = 0; row < height; row++) {
            middles[row] = getMiddle(width, height, push, row);
        }
    }

    int getMiddle(int row) {
        return middles[row];
    }

    int clampRow(int row) {
        return Mth.clamp(row, 0, middles.length - 1);
    }

    private int getStart(int row) {
        return Math.min(middles[row], middles[clampRow(row + 1)]) - WIDTH / 2;
    }

    private int getEnd(int row) {
        return Math.max(middles[row], middles[clampRow(row + 1)]) + WIDTH / 2 + 1;
    }

    void draw(StageQuads quads, float time) {
        float pulse = 0.8f + 0.2f * ModeStage.getWave(time, 3, 0);
        BufferBuilder glow = StageQuads.beginFills(true);
        for (int row = 0; row < middles.length; row++) {
            for (int i = 0; i < GLOW.length; i++) {
                int left = getStart(row) - (i + 1) * GLOW_STEP;
                int right = getEnd(row) + i * GLOW_STEP;
                quads.addFill(glow, left, row, GLOW_STEP, 1, ModeSide.BLUE, GLOW[i] * pulse);
                quads.addFill(glow, right, row, GLOW_STEP, 1, ModeSide.GOLD, GLOW[i] * pulse);
            }
        }
        StageQuads.endFills(glow);

        BufferBuilder line = StageQuads.beginFills(false);
        for (int row = 0; row < middles.length; row++) {
            int start = getStart(row);
            quads.addFill(line, start, row, getEnd(row) - start, 1, Draw.WHITE, 1);
        }
        StageQuads.endFills(line);
    }
}
