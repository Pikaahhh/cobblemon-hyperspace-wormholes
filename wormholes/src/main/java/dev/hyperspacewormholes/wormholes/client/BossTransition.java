package dev.hyperspacewormholes.wormholes.client;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.hyperspacewormholes.wormholes.network.BossTransitionPayload;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.opengl.GL11;

/** Draws the screen wipes used by boss fights. */
public final class BossTransition {
    private static final int BARS = 16;

    private static @Nullable BossTransitionPayload playing;
    private static int age;

    private BossTransition() {}

    public static void start(BossTransitionPayload payload) {
        playing = payload;
        age = 0;
    }

    public static void tick(Minecraft mc) {
        if (playing == null) return;
        if (mc.level == null || ++age > playing.length() + playing.ui()) playing = null;
    }

    public static boolean hidesUi() {
        return playing != null;
    }

    public static void draw(GuiGraphics graphics, DeltaTracker delta) {
        BossTransitionPayload payload = playing;
        if (payload == null) return;
        float time = age + delta.getGameTimeDeltaPartialTick(false);
        if (time >= payload.length()) return;
        int width = graphics.guiWidth(), height = graphics.guiHeight();
        graphics.flush();
        RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
        if (time < payload.flash()) {
            float phase = time / payload.flash() * 4f;
            if ((int) phase % 2 == 0) {
                float alpha = 1f - Math.abs(phase % 1f * 2f - 1f);
                graphics.fill(0, 0, width, height, ((int) (alpha * 255) << 24) | 0xFFFFFF);
            }
            return;
        }
        float cover;
        if (time < payload.black()) {
            cover = ease((time - payload.flash()) / Math.max(1, payload.close()));
        } else if (time < payload.black() + payload.hold()) {
            cover = 1f;
        } else {
            cover = 1f - ease((time - payload.black() - payload.hold()) / Math.max(1, payload.open()));
        }
        if (cover <= 0f) return;
        int across = payload.vertical() ? height : width;
        int along = payload.vertical() ? width : height;
        int length = Mth.ceil(across * Mth.clamp(cover, 0f, 1f));
        for (int i = 0; i < BARS; i++) {
            int from = along * i / BARS, to = along * (i + 1) / BARS;
            int start = i % 2 == 0 ? 0 : across - length;
            if (payload.vertical()) {
                graphics.fill(from, start, to, start + length, 0xFF000000);
            } else {
                graphics.fill(start, from, start + length, to, 0xFF000000);
            }
        }
    }

    private static float ease(float x) {
        x = Mth.clamp(x, 0f, 1f);
        return x * x * (3f - 2f * x);
    }
}
