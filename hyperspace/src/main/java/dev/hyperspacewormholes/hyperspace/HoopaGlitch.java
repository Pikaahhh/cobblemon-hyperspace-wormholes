package dev.hyperspacewormholes.hyperspace;

import dev.hyperspacewormholes.wormholes.client.WormholesClient;
import net.fabricmc.fabric.api.client.networking.v1.*;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.*;

public final class HoopaGlitch {
    private static final int[] COLOURS = {0xFF00FF, 0x00FFFF, 0x000000, 0x6A00FF, 0xFFFFFF, 0xF3FF00};
    private static final int LINGER_MS = 660;

    private static long hideAt = -1;
    private static long glitchEndsAt = -1;
    private static int glitchMs;
    private static boolean hidden;

    private HoopaGlitch() {}

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(HoopaEvent.GlitchPacket.TYPE, (packet, context) -> {
            HyperspaceMusic.startGlitch(packet.ticks());
            reset();
            glitchMs = Math.max(1, packet.ticks()) * 50;
            if (packet.ticks() <= 0) return;
            hideAt = System.currentTimeMillis() + glitchMs;
            glitchEndsAt = hideAt + LINGER_MS;
        });
        WormholesClient.onDisconnect(HoopaGlitch::reset);
    }

    private static void reset() {
        hideAt = -1;
        glitchEndsAt = -1;
        hidden = false;
    }

    // The task list asks every frame. That's also what keeps hidden up to date
    static boolean isTaskListHidden() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.level.dimension() != Hyperspace.HYPERSPACE) hidden = false;
        if (hideAt >= 0 && System.currentTimeMillis() >= hideAt) {
            hideAt = -1;
            hidden = true;
        }
        return hidden;
    }

    static int getGlitchedChars(int total, int step) {
        if (hideAt < 0) return 0;
        float progress = 1 - (hideAt - System.currentTimeMillis()) / (float) glitchMs;
        return Math.min(total, (int) Math.ceil(total * progress / step) * step);
    }

    static void draw(GuiGraphics graphics, int width, int height) {
        long now = System.currentTimeMillis();
        if (now >= glitchEndsAt || width <= 0 || height <= 0) return;
        float progress = 1 - (glitchEndsAt - now) / (float) (glitchMs + LINGER_MS);
        float strength = (float) Math.sin(Math.PI * progress);
        RandomSource random = RandomSource.create(now / 33);
        graphics.fill(0, 0, width, height, argb(0x1A0033, 0.25f * strength));
        drawTears(graphics, width, height, strength, random);
        drawSpecks(graphics, width, height, strength, random);
    }

    private static void drawTears(GuiGraphics graphics, int width, int height, float strength, RandomSource random) {
        int amount = 4 + (int) (14 * strength);
        for (int i = 0; i < amount; i++) {
            int y = random.nextInt(height);
            int endY = Math.min(y + 1 + random.nextInt(Math.max(2, height / 14)), height);
            int shift = (int) ((random.nextFloat() - 0.5f) * width * 0.3f * strength);
            int colour = Util.getRandom(COLOURS, random);
            float alpha = (0.25f + 0.6f * random.nextFloat()) * strength;
            int from = Math.max(0, shift);
            int to = Math.min(width, width + shift);
            graphics.fill(from, y, to, endY, argb(colour, alpha));
            if (endY >= height) continue;
            int opposite = argb(colour ^ 0xFFFFFF, alpha * 0.7f);
            graphics.fill(from + 3, endY, Math.min(width, to + 3), endY + 1, opposite);
        }
    }

    private static void drawSpecks(GuiGraphics graphics, int width, int height, float strength, RandomSource random) {
        for (int i = 0; i < 30 * strength; i++) {
            int x = random.nextInt(width);
            int y = random.nextInt(height);
            int size = 1 + random.nextInt(4);
            int colour = argb(Util.getRandom(COLOURS, random), 0.8f * strength);
            graphics.fill(x, y, Math.min(width, x + size * 3), Math.min(height, y + size), colour);
        }
    }

    private static int argb(int rgb, float alpha) {
        return FastColor.ARGB32.color((int) (Mth.clamp(alpha, 0f, 1f) * 255), rgb);
    }
}
