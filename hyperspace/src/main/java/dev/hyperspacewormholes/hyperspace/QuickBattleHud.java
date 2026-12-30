package dev.hyperspacewormholes.hyperspace;

import com.cobblemon.mod.common.api.moves.MoveTemplate;
import com.cobblemon.mod.common.client.CobblemonResources;
import com.cobblemon.mod.common.client.gui.TypeIcon;
import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.client.*;
import net.minecraft.client.gui.*;
import net.minecraft.network.chat.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

public class QuickBattleHud {
    private static final ResourceLocation TILE = ResourceLocation.fromNamespaceAndPath("cobblemon", "textures/gui/battle/battle_move.png");
    private static final ResourceLocation TILE_OVERLAY =
            ResourceLocation.fromNamespaceAndPath("cobblemon", "textures/gui/battle/battle_move_overlay.png");
    private static final int TILE_WIDTH = 92, TILE_HEIGHT = 24;
    private static final int COLUMN_GAP = 14, ROW_GAP = 12;
    private static final int MARGIN = 8;
    private static final int MONEY_HEIGHT = 24;

    private static final int TYPE_X = -9, TYPE_Y = 3;
    private static final int NAME_X = 12, NAME_Y = 2, NAME_WIDTH = TILE_WIDTH - 18;
    private static final int SECOND_LINE_WIDTH = 32;
    private static final int PP_RIGHT = TILE_WIDTH - 6, PP_Y = 13, PP_GAP = 3;
    private static final int KEY_BOTTOM = 3;
    private static final int WHITE = 0xFFFFFF;

    private static boolean moneyInCorner;

    static void render(GuiGraphics graphics, DeltaTracker delta) {
        if (!QuickBattleTargeting.canAttack() || QuickBattleTargeting.moves.isEmpty()) return;
        Font font = Minecraft.getInstance().font;
        int left = graphics.guiWidth() - MARGIN - 2 * TILE_WIDTH - COLUMN_GAP;
        int top = graphics.guiHeight() - MARGIN - 2 * TILE_HEIGHT - ROW_GAP - (moneyInCorner ? MONEY_HEIGHT : 0);
        RenderSystem.enableBlend();
        for (int slot = 0; slot < QuickBattleTargeting.moves.size(); slot++) {
            int x = left + slot % 2 * (TILE_WIDTH + COLUMN_GAP);
            int y = top + slot / 2 * (TILE_HEIGHT + ROW_GAP);
            if (QuickBattleTargeting.getMove(slot) != null) drawMove(graphics, font, slot, x, y);
        }
        RenderSystem.disableBlend();
    }

    private static void drawMove(GuiGraphics graphics, Font font, int slot, int x, int y) {
        MoveTemplate move = QuickBattleTargeting.getMove(slot);
        QuickBattlePackets.MoveInfo info = QuickBattleTargeting.moves.get(slot);
        int cooldown = QuickBattleTargeting.cooldowns[slot];
        boolean usable = QuickBattleTargeting.isUsable(slot);
        float alpha = usable ? 1f : 0.5f;
        Vec3 hue = Vec3.fromRGB24(move.getElementalType().getHue());
        graphics.setColor((float) hue.x, (float) hue.y, (float) hue.z, alpha);
        graphics.blit(TILE, x, y, 0, usable ? 0 : TILE_HEIGHT, TILE_WIDTH, TILE_HEIGHT, TILE_WIDTH, TILE_HEIGHT * 2);
        graphics.setColor(1f, 1f, 1f, alpha);
        graphics.blit(TILE_OVERLAY, x, y, 0, 0, TILE_WIDTH, TILE_HEIGHT, TILE_WIDTH, TILE_HEIGHT);
        graphics.setColor(1f, 1f, 1f, 1f);
        new TypeIcon(x + TYPE_X, y + TYPE_Y, move.getElementalType(), null, false, false, 15f, 7.5f, alpha).render(graphics);

        MutableComponent ppText;
        if (cooldown > 0) {
            ppText = Component.literal((cooldown + 19) / 20 + "s").withStyle(ChatFormatting.RED);
        } else {
            ppText = useLargeFont(Component.literal(info.pp() + "/" + info.maxPp()));
        }
        int ppWidth = font.width(ppText);
        int secondLineWidth = Math.min(NAME_WIDTH - ppWidth - PP_GAP, SECOND_LINE_WIDTH);
        Component name = useLargeFont(move.getDisplayName().copy());
        MoveNames.draw(graphics, font, name, x + NAME_X, y + NAME_Y, NAME_WIDTH, secondLineWidth, WHITE);
        graphics.drawString(font, ppText, x + PP_RIGHT - ppWidth, y + PP_Y, WHITE, true);
        Component key = QuickBattleTargeting.MOVE_KEYS.get(slot).getTranslatedKeyMessage();
        graphics.drawString(font, key, x - font.width(key) / 2, y + KEY_BOTTOM - font.lineHeight, WHITE, true);
    }

    private static MutableComponent useLargeFont(MutableComponent text) {
        return text.withStyle(style -> style.withFont(CobblemonResources.INSTANCE.getDEFAULT_LARGE()).withBold(true));
    }

    static void updateMoneyCorner() {
        moneyInCorner = isMoneyBottomRight();
    }

    private static boolean isMoneyBottomRight() {
        if (!FabricLoader.getInstance().isModLoaded("cobbledollars")) return false;
        try {
            Class<?> client = Class.forName("fr.harmex.cobbledollars.common.client.CobbleDollarsClient");
            Object config = client.getMethod("getConfig").invoke(client.getField("INSTANCE").get(null));
            return String.valueOf(config.getClass().getMethod("getOverlayPosition").invoke(config)).equalsIgnoreCase("BOTTOM_RIGHT");
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            return false;
        }
    }
}
