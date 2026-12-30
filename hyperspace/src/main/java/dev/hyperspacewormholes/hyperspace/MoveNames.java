package dev.hyperspacewormholes.hyperspace;

import java.util.List;
import net.minecraft.client.gui.*;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

public class MoveNames {
    private static final float MIN_SCALE = 0.5f;
    private static final float SCALE_STEP = 0.05f;

    public static void draw(GuiGraphics graphics, Font font, Component name, float x, float y, int maxWidth, int secondLineWidth,
                            int colour) {
        float scale = 1;
        List<FormattedCharSequence> lines = font.split(name, maxWidth);
        while (scale - SCALE_STEP >= MIN_SCALE
                && (lines.size() > 2 || lines.size() == 2 && font.width(lines.get(1)) * scale > secondLineWidth)) {
            scale -= SCALE_STEP;
            lines = font.split(name, (int) (maxWidth / scale));
        }
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0);
        graphics.pose().scale(scale, scale, 1f);
        for (int i = 0; i < Math.min(2, lines.size()); i++) {
            graphics.drawString(font, lines.get(i), 0, i * (font.lineHeight - 1), colour, true);
        }
        graphics.pose().popPose();
    }
}
