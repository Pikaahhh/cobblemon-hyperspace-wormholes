package dev.hyperspacewormholes.wormholes.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.GuiGraphics;

// Battle Extras draws its turn counter and weather right where our boss bar goes, so they move to the top right for the fight
public final class BattleExtrasLayout {
    private static final int EDGE_GAP = 12;
    private static final int TURN_COUNTER_WIDTH = 80;
    private static final int TURN_COUNTER_TOP = 4;
    private static final int FIELD_RAISE = 2;

    public static void drawTurnCounter(GuiGraphics graphics, Operation<Void> original) {
        PoseStack pose = graphics.pose();
        pose.pushPose();
        if (BossHud.isShowing()) pose.translate(getCornerOffset(graphics), TURN_COUNTER_TOP, 0f);
        original.call(graphics);
        pose.popPose();
    }

    public static void drawField(GuiGraphics graphics, Operation<Void> original) {
        graphics.pose().pushPose();
        original.call(graphics);
        graphics.pose().popPose();
    }

    public static void moveFieldLine(GuiGraphics graphics, int right) {
        if (!BossHud.isShowing()) return;
        int room = graphics.guiWidth() - EDGE_GAP - right;
        graphics.pose().popPose();
        graphics.pose().pushPose();
        graphics.pose().translate(Math.min(getCornerOffset(graphics), room), -FIELD_RAISE, 0f);
    }

    private static int getCornerOffset(GuiGraphics graphics) {
        return (graphics.guiWidth() - TURN_COUNTER_WIDTH) / 2 - EDGE_GAP;
    }
}
