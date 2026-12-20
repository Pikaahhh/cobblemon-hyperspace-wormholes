package dev.hyperspacewormholes.hyperspace;

import com.cobblemon.mod.common.api.pokedex.PokedexEntryProgress;
import com.cobblemon.mod.common.api.types.ElementalType;
import com.cobblemon.mod.common.api.types.ElementalTypes;
import com.cobblemon.mod.common.client.CobblemonClient;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A spatial distortion's hover card on the maps: its name, types and stars on the left, and past the slash the wild
 * Pokemon in its Hyperspace as silhouettes, common to rare. Pokemon the player has seen in their Pokedex are in colour,
 * and anything the server doesn't name is a "?".
 * It's drawn beside the mouse like a tooltip, but at its own scale: the GUI scale rounded to a multiple of 4, or less if
 * the window is too narrow. That keeps the type orbs sharp.
 */
final class HyperspaceCard {
    private static final int WIDTH = 244, HEIGHT = 74, RADIUS = 6;
    /** The slash's x on the top row. It goes down to the left at 45 degrees. */
    private static final int SLASH_TOP = 130;
    private static final int TEXT_X = 7, TITLE_Y = 6, TYPES_Y = 19, STARS_Y = HEIGHT - 13;
    /** Each row of silhouettes ends at CELLS_RIGHT. The slash leaves room for one more in the bottom row. */
    private static final int CELLS_RIGHT = WIDTH - 3, CELL = 27, TOP = 4, BOTTOM = 5, POKEMON_W = 25, POKEMON_H = 29;
    private static final int TOP_FEET = 35, BOTTOM_FEET = HEIGHT - 5, ONE_ROW_FEET = 52;
    private static final int MOUSE_DX = 12, MOUSE_DY = -12, EDGE = 4;
    /** The depth vanilla draws tooltips at. */
    private static final int TOOLTIP_Z = 400;
    private static final int ORB = 36, ORB_GAP = 2, BIG_ORBS = 4, ORBS_PER_ROW = 8;
    private static final int QUESTION_SCALE = 3;

    private static final int CREAM = 0xFFF6E7C5, RIM = 0xFFB4A487, SILHOUETTE = 0xFF263448, STARS = 0xFFFFC83C;
    private static final ResourceLocation BACKGROUND = Hyperspace.id("textures/map/card.png");
    /** Cobblemon's 36 px type orbs, 18 in a row. */
    private static final ResourceLocation ORBS = ResourceLocation.fromNamespaceAndPath("cobblemon", "textures/gui/types.png");
    private static final int ORBS_W = ORB * 18;
    private static final int[] INSETS = insets();

    private static final int MAX_MODELS = 48;
    private static final Map<String, CardModel> MODELS = new HashMap<>();

    private HyperspaceCard() {}

    static void show(GuiGraphics graphics, MapDistortions.Mark mark, int mouseX, int mouseY) {
        Minecraft mc = Minecraft.getInstance();
        Font font = mc.font;
        Window window = mc.getWindow();
        int guiScale = Math.max(1, (int) window.getGuiScale());
        int windowWidth = window.getWidth(), windowHeight = window.getHeight(), edge = EDGE * guiScale;
        int scale = scale(guiScale, windowWidth - 2 * edge);
        int w = WIDTH * scale, h = HEIGHT * scale;
        int x = (mouseX + MOUSE_DX) * guiScale, y = (mouseY + MOUSE_DY) * guiScale;
        if (x + w > windowWidth - edge) x = (mouseX - MOUSE_DX) * guiScale - w;
        x = Math.max(0, Math.min(Math.max(edge, x), windowWidth - w));
        y = Math.max(0, Math.min(Math.max(edge, y), windowHeight - h - edge));
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, TOOLTIP_Z);
        graphics.pose().scale(1f / guiScale, 1f / guiScale, 1f);
        graphics.pose().translate(x, y, 0);
        graphics.pose().scale(scale, scale, 1f);
        try {
            drawBackground(graphics);
            graphics.drawString(font, Component.translatable("distortion.hyperspace_wormholes.card").withStyle(ChatFormatting.BOLD), TEXT_X, TITLE_Y, CREAM, true);
            drawTypes(graphics, mark.types(), scale);
            graphics.drawString(font, DonutBoosts.starText(mark.stars()), TEXT_X, STARS_Y, STARS, true);
            graphics.flush();
            // the scissor ignores the pose, so it's in window pixels
            RenderSystem.enableScissor(x, windowHeight - y - h, w, h);
            drawPokemon(graphics, font, mark.pokemon());
            graphics.flush();
            RenderSystem.disableScissor();
        } finally {
            graphics.pose().popPose();
        }
    }

    /** Window pixels per card pixel, with the card no wider than room. */
    private static int scale(int guiScale, int room) {
        int scale = 4 * Math.max(1, Math.round(guiScale / 4f));
        while (scale > 2 && WIDTH * scale > room) scale -= 2;
        return scale;
    }

    private static void drawBackground(GuiGraphics graphics) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        for (int y = 0; y < HEIGHT; y++) {
            int left = INSETS[y], right = WIDTH - left, slash = SLASH_TOP - y;
            graphics.blit(BACKGROUND, left, y, right - left, 1, left, y, right - left, 1, WIDTH, HEIGHT);
            graphics.fill(slash, y, right, y + 1, CREAM);
            graphics.fill(slash, y, slash + 1, y + 1, RIM);
        }
    }

    /** The types as Cobblemon's orbs, smaller when there are too many for one row. */
    private static void drawTypes(GuiGraphics graphics, List<String> types, int scale) {
        boolean small = types.size() > BIG_ORBS;
        int texel = Math.max(1, small ? scale / 4 : scale / 2);
        int step = ORB * texel + (small ? 0 : ORB_GAP * scale);
        graphics.pose().pushPose();
        graphics.pose().scale(1f / scale, 1f / scale, 1f);
        int i = 0;
        for (String name : types) {
            ElementalType type = ElementalTypes.get(name);
            if (type == null) continue;
            int column = i % ORBS_PER_ROW, row = i / ORBS_PER_ROW;
            graphics.pose().pushPose();
            graphics.pose().translate(TEXT_X * scale + column * step, TYPES_Y * scale + row * step, 0);
            graphics.pose().scale(texel, texel, 1f);
            graphics.blit(ORBS, 0, 0, ORB * type.getTextureXMultiplier(), 0f, ORB, ORB, ORBS_W, ORB);
            graphics.pose().popPose();
            i++;
        }
        graphics.pose().popPose();
    }

    private static void drawPokemon(GuiGraphics graphics, Font font, List<String> pokemon) {
        List<String> shown = pokemon.isEmpty() ? List.of("") : pokemon.subList(0, Math.min(pokemon.size(), TOP + BOTTOM));
        int top = Math.min(shown.size(), TOP), bottom = shown.size() - top;
        if (bottom == 0) {
            // a short row on its own is centred in the top row's cells
            drawRow(graphics, font, shown, CELLS_RIGHT - (TOP - top) * CELL / 2f, ONE_ROW_FEET);
        } else {
            drawRow(graphics, font, shown.subList(0, top), CELLS_RIGHT, TOP_FEET);
            drawRow(graphics, font, shown.subList(top, shown.size()), CELLS_RIGHT, BOTTOM_FEET);
        }
    }

    private static void drawRow(GuiGraphics graphics, Font font, List<String> row, float right, int feet) {
        for (int i = 0; i < row.size(); i++) {
            drawOne(graphics, font, row.get(i), right - (row.size() - i - 0.5f) * CELL, feet);
        }
    }

    private static void drawOne(GuiGraphics graphics, Font font, String pokemon, float middle, int feet) {
        CardModel model = pokemon.isEmpty() ? null : model(pokemon);
        if (model != null) {
            model.draw(graphics, middle, feet, POKEMON_W, POKEMON_H, seen(pokemon) ? 0 : SILHOUETTE);
            return;
        }
        Component question = Component.literal("?").withStyle(ChatFormatting.BOLD);
        graphics.pose().pushPose();
        graphics.pose().translate(middle, feet, 0);
        graphics.pose().scale(QUESTION_SCALE, QUESTION_SCALE, 1f);
        graphics.drawString(font, question, -(font.width(question) - 1) / 2, -7, SILHOUETTE, false);
        graphics.pose().popPose();
    }

    private static CardModel model(String pokemon) {
        if (MODELS.size() > MAX_MODELS && !MODELS.containsKey(pokemon)) MODELS.clear();
        return MODELS.computeIfAbsent(pokemon, key -> {
            String[] parts = key.split(" ");
            return CardModel.of(parts[0], Arrays.asList(parts).subList(1, parts.length));
        });
    }

    private static boolean seen(String pokemon) {
        ResourceLocation id = ResourceLocation.tryParse(pokemon.split(" ")[0]);
        return id != null && CobblemonClient.INSTANCE.getClientPokedexData().getHighestKnowledgeForSpecies(id) != PokedexEntryProgress.UNREGISTERED;
    }

    /** How far each row is cut in for the rounded corners. */
    private static int[] insets() {
        int[] insets = new int[HEIGHT];
        for (int y = 0; y < HEIGHT; y++) {
            double middle = y + 0.5, dy = middle - Mth.clamp(middle, RADIUS, HEIGHT - RADIUS);
            int x = 0;
            while (x < RADIUS && Mth.square(RADIUS - x - 0.5) + dy * dy > RADIUS * RADIUS + 0.25) x++;
            insets[y] = x;
        }
        return insets;
    }
}
