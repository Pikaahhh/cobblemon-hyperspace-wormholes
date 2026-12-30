package dev.hyperspacewormholes.wormholes.client.render;

import com.mojang.blaze3d.platform.Window;
import dev.hyperspacewormholes.wormholes.client.WarpEntryClose;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;

// Works in cells as big as the pixels in the rest of the light, counted from the middle of the circle
public final class WarpWhite {
    public interface Cells {
        void fill(int x0, int y0, int x1, int y1, int part);
    }

    static final float SWELLS_FROM = 37.5f;
    static final float COVERED = 50f;
    private static final int RIM = 2;
    private static final float RIM_FROM = 38.3f;
    private static final float RIM_EACH = 1.3f;

    private static int cell = 1;
    private static int wide;
    private static int high;
    private static int middleX;
    private static int middleY;
    private static int cellsLeft;
    private static int cellsRight;
    private static int cellsDown;
    private static int cellsUp;
    private static float point;
    private static float[] inner = Draw.WHITE;
    private static float[] outer = Draw.WHITE;

    static void aim(float x, float y, float pixel, float pointRadius, float[] ball, float[] ring) {
        Window window = Minecraft.getInstance().getWindow();
        wide = window.getWidth();
        high = window.getHeight();
        cell = Math.max(1, Math.round(pixel * high / 2f));
        middleX = Math.round(wide / 2f + x * high / 2f);
        middleY = Math.round(high / 2f - y * high / 2f);
        cellsLeft = Mth.ceil(middleX / (float) cell) + 1;
        cellsRight = Mth.ceil((wide - middleX) / (float) cell) + 1;
        cellsUp = Mth.ceil(middleY / (float) cell) + 1;
        cellsDown = Mth.ceil((high - middleY) / (float) cell) + 1;
        point = toCells(pointRadius);
        inner = ball;
        outer = ring;
    }

    static float toCells(float halfHeights) {
        return halfHeights * high / 2f / cell;
    }

    static float getCellSize() {
        return cell * 2f / high;
    }

    static float getSnappedX() {
        return (middleX * 2f - wide) / high;
    }

    static float getSnappedY() {
        return (high - middleY * 2f) / high;
    }

    static float getCornerDistance() {
        float x = Math.max(cellsLeft, cellsRight);
        float y = Math.max(cellsUp, cellsDown);
        return Mth.sqrt(x * x + y * y) + 1;
    }

    public static boolean swelling(float partialTick) {
        return point > 0 && WarpEntryClose.isWhitening() && WarpEntryClose.getFrame(partialTick) >= SWELLS_FROM;
    }

    public static void draw(Cells out, float partialTick) {
        float frame = WarpEntryClose.getFrame(partialTick);
        float t = Mth.clamp((frame - SWELLS_FROM) / (COVERED - SWELLS_FROM), 0, 1);
        float timesBigger = Math.max(1, getCornerDistance() / point);
        float radius = point * (float) Math.pow(timesBigger, Math.pow(t, 1.6));
        int rim = Mth.floor((frame - RIM_FROM) / RIM_EACH) + 1;
        drawCircle(out, radius, Mth.clamp(rim, 0, RIM), Mth.clamp(rim - RIM, 0, RIM));
    }

    static void drawCircle(Cells out, float radius, int firstRim, int secondRim) {
        float middle = radius + firstRim;
        float edge = middle + secondRim;
        int top = Math.min(cellsUp, Mth.ceil(edge));
        int row = -Math.min(cellsDown, Mth.ceil(edge));
        while (row < top) {
            int white = getRowWidth(radius, row);
            int first = Math.max(white, getRowWidth(middle, row));
            int second = Math.max(first, getRowWidth(edge, row));
            int to = row + 1;
            while (to < top
                    && getRowWidth(radius, to) == white
                    && Math.max(white, getRowWidth(middle, to)) == first
                    && Math.max(first, getRowWidth(edge, to)) == second) {
                to++;
            }
            fillSpan(out, -white, white, row, to, 0);
            fillSpan(out, -first, -white, row, to, 1);
            fillSpan(out, white, first, row, to, 1);
            fillSpan(out, -second, -first, row, to, 2);
            fillSpan(out, first, second, row, to, 2);
            row = to;
        }
    }

    private static void fillSpan(Cells out, int from, int to, int y0, int y1, int part) {
        int x0 = Math.max(-cellsLeft, from);
        int x1 = Math.min(cellsRight, to);
        if (x0 < x1) out.fill(x0, y0, x1, y1, part);
    }

    private static int getRowWidth(float radius, int row) {
        boolean isBig = radius > 3;
        float height = Math.abs(row + 0.5f);
        if (isBig) height = Math.max(height, 1.5f);
        float square = radius * radius - height * height;
        if (square <= 0) return 0;
        int cells = Mth.floor(Mth.sqrt(square) + 0.5f);
        if (isBig && cells < 2) return 0;
        return cells;
    }

    public static int cellPixels() {
        return cell;
    }

    public static int middleX() {
        return middleX;
    }

    public static int middleY() {
        return middleY;
    }

    public static int colour(int part) {
        if (part == 0) return 0xFFFFFFFF;
        float[] rgb = part == 1 ? inner : outer;
        return 0xFF000000 | (int) (rgb[0] * 255) << 16 | (int) (rgb[1] * 255) << 8 | (int) (rgb[2] * 255);
    }
}
