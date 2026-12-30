package dev.hyperspacewormholes.wormholes.client;

import dev.hyperspacewormholes.wormholes.Wormholes;
import dev.hyperspacewormholes.wormholes.ride.*;
import net.minecraft.client.*;
import net.minecraft.client.gui.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

public final class RideHud {
    private static final ResourceLocation BAR_BACKGROUND = ResourceLocation.withDefaultNamespace("hud/experience_bar_background");
    private static final ResourceLocation BAR_PROGRESS = Wormholes.id("hud/stamina_bar_progress");
    private static final int BAR_WIDTH = 182;
    private static final int BLINK_TICKS = 5;
    private static final int[] SECTION_ENDS =
            {0, 10, 20, 30, 40, 50, 60, 70, 80, 90, 101, 111, 121, 131, 141, 151, 161, 171, 182};

    public static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        float partialTick = delta.getGameTimeDeltaPartialTick(false);
        float arrival = RideClient.getArrival(partialTick);
        if (!RideClient.isActive() || mc.options.hideGui || arrival <= 0.04f) return;
        int width = g.guiWidth();
        int height = g.guiHeight();
        int band = height / 5;
        int shade = (int) (0xB0 * arrival) << 24 | 0x060212;
        g.fillGradient(0, 0, width, band, shade, 0x00060212);
        g.fillGradient(0, height - band, width, height, 0x00060212, shade);

        int alpha = (int) (arrival * 255);
        // Nearly invisible text gets drawn solid
        if (alpha > 8) drawDistance(g, mc.font, RideClient.getWarpDistance(partialTick), alpha << 24);
        g.drawString(mc.font, Component.translatable("hyperspace_wormholes.hud.controls"), 6, height - 12,
                (int) (0xC0 * arrival) << 24 | 0xFFFFFF);
        drawStamina(g, (width - BAR_WIDTH) / 2, height - 10 + (int) ((1 - arrival) * 16));
    }

    private static void drawDistance(GuiGraphics g, Font font, double warp, int alpha) {
        int right = g.guiWidth() - 8;
        Component label = Component.translatable("hyperspace_wormholes.hud.distance_title");
        g.drawString(font, label, right - font.width(label), 10, alpha | 0xFFE9A8);

        Component value = getDistance(warp);
        g.pose().pushPose();
        g.pose().translate(right, 22, 0);
        g.pose().scale(1.5f, 1.5f, 1f);
        g.drawString(font, value, -font.width(value), 0, alpha | 0xB8C8FF);
        g.pose().popPose();
    }

    private static Component getDistance(double warp) {
        if (RideClient.getLayout().gameColours() && !RideClient.getLayout().isFixed()) {
            String lightYears = String.format("%,d", (long) WarpTunnel.getLightYears(warp));
            return Component.translatable("hyperspace_wormholes.hud.light_years", lightYears);
        }
        return Component.translatable("hyperspace_wormholes.hud.distance", String.format("%,.2f", warp / 1000.0));
    }

    private static void drawStamina(GuiGraphics g, int x, int y) {
        int halves = RideClient.getStaminaHalves();
        int full = Math.min(halves / 2, Stamina.SECTIONS);
        int fill = SECTION_ENDS[full];
        if (halves % 2 == 1 && full < Stamina.SECTIONS) fill += (SECTION_ENDS[full + 1] - SECTION_ENDS[full]) / 2;

        int ticksFlown = Math.max(0, (int) RideClient.getTime(0) - WarpTunnel.OPENING_TICKS);
        int untilDrain = Stamina.DRAIN_INTERVAL_TICKS - ticksFlown % Stamina.DRAIN_INTERVAL_TICKS;
        boolean blinkedOff = untilDrain <= BLINK_TICKS * 6 && (untilDrain - 1) / BLINK_TICKS % 2 == 1;
        if (full > 0 && halves % 2 == 0 && !RideClient.isExhausted() && blinkedOff) fill = SECTION_ENDS[full - 1];

        g.blitSprite(BAR_BACKGROUND, x, y, BAR_WIDTH, 5);
        if (fill > 0) g.blitSprite(BAR_PROGRESS, BAR_WIDTH, 5, 0, 0, x, y, fill, 5);
    }
}
