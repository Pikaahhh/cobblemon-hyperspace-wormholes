package dev.hyperspacewormholes.wormholes.client;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.hyperspacewormholes.wormholes.network.BossTransitionPayload;
import net.minecraft.client.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import org.lwjgl.opengl.GL11;

public final class BossTransition {
    private static final int BARS = 16;
    private static final BossTransitionPayload NONE = new BossTransitionPayload(false, 0, 0, 0, 0, 0);
    private static BossTransitionPayload playing = NONE;
    private static int age;

    public static void start(BossTransitionPayload payload) {
        playing = payload;
        age = 0;
    }

    public static void tick(Minecraft mc) {
        if (mc.level != null) age++;
        if (mc.level == null || age > playing.getLength() + playing.hideUiTicks()) playing = NONE;
    }

    public static boolean hidesUi() {
        return playing != NONE;
    }

    public static void draw(GuiGraphics graphics, DeltaTracker delta) {
        float time = age + delta.getGameTimeDeltaPartialTick(false);
        if (time >= playing.getLength()) return;
        int width = graphics.guiWidth();
        int height = graphics.guiHeight();
        // Items and text on the HUD show through the bars without this
        graphics.flush();
        RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
        if (time < playing.flash()) {
            drawFlash(graphics, time, width, height);
            return;
        }
        float cover = getCover(time);
        if (cover <= 0f) return;

        int across = playing.vertical() ? height : width;
        int along = playing.vertical() ? width : height;
        int length = Mth.ceil(across * cover);
        for (int i = 0; i < BARS; i++) {
            int from = along * i / BARS;
            int to = along * (i + 1) / BARS;
            int start = i % 2 == 0 ? 0 : across - length;
            if (playing.vertical()) graphics.fill(from, start, to, start + length, 0xFF000000);
            else graphics.fill(start, from, start + length, to, 0xFF000000);
        }
    }

    private static void drawFlash(GuiGraphics graphics, float time, int width, int height) {
        float quarter = time / playing.flash() * 4f;
        if ((int) quarter % 2 != 0) return;
        float alpha = 1f - Math.abs(quarter % 1f * 2f - 1f);
        graphics.fill(0, 0, width, height, ((int) (alpha * 255) << 24) | 0xFFFFFF);
    }

    private static float getCover(float time) {
        if (time < playing.getBlackTick()) {
            return SmoothCurve.ease((time - playing.flash()) / Math.max(1, playing.close()));
        }
        float opening = time - playing.getBlackTick() - playing.hold();
        if (opening < 0) return 1f;
        return 1f - SmoothCurve.ease(opening / Math.max(1, playing.open()));
    }
}
