package dev.hyperspacewormholes.hyperspace;

import com.cobblemon.mod.common.api.pokedex.PokedexEntryProgress;
import com.cobblemon.mod.common.api.types.*;
import com.cobblemon.mod.common.client.CobblemonClient;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;
import java.util.*;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

final class HyperspaceCard {
    private static final int WIDTH = 244, HEIGHT = 74;
    private static final int CORNER = 6;
    private static final int TEXT_X = 7;
    private static final int TYPES_Y = 19;
    private static final int CELLS_RIGHT = WIDTH - 3;
    private static final int CELL_WIDTH = 27;
    private static final int TOP_ROW_SIZE = 4;
    private static final int MAX_SHOWN = 9;
    private static final int MOUSE_GAP = 12;
    private static final int SCREEN_GAP = 4;
    private static final int SLASH_X = 130;
    private static final int MODEL_WIDTH = 25, MODEL_HEIGHT = 29;
    private static final int ONLY_ROW_FEET = 52, TOP_ROW_FEET = 35, BOTTOM_ROW_FEET = HEIGHT - 5;
    private static final int MAX_LOADED = 48;
    private static final int ORB = 36, ORBS_IN_TEXTURE = 18;

    private static final int CREAM = 0xFFF6E7C5;
    private static final int RIM = 0xFFB4A487;
    private static final int SILHOUETTE = 0xFF263448;
    private static final int STARS = 0xFFFFC83C;
    private static final ResourceLocation BACKGROUND = Hyperspace.id("textures/map/card.png");
    private static final ResourceLocation ORBS = ResourceLocation.fromNamespaceAndPath("cobblemon", "textures/gui/types.png");
    private static final Map<String, CardModel> models = new HashMap<>();

    static void show(GuiGraphics graphics, MapDistortions.Mark mark, int mouseX, int mouseY) {
        Font font = Minecraft.getInstance().font;
        Window window = Minecraft.getInstance().getWindow();
        int guiScale = Math.max(1, (int) window.getGuiScale());
        int edge = SCREEN_GAP * guiScale;
        int windowWidth = window.getWidth(), windowHeight = window.getHeight();
        int scale = 4 * Math.max(1, Math.round(guiScale / 4f));
        while (scale > 2 && WIDTH * scale > windowWidth - 2 * edge) scale -= 2;
        int w = WIDTH * scale, h = HEIGHT * scale;

        int x = (mouseX + MOUSE_GAP) * guiScale, y = (mouseY - MOUSE_GAP) * guiScale;
        if (x + w > windowWidth - edge) x = (mouseX - MOUSE_GAP) * guiScale - w;
        x = Math.max(0, Math.min(Math.max(edge, x), windowWidth - w));
        y = Math.max(0, Math.min(Math.max(edge, y), windowHeight - h - edge));

        graphics.pose().pushPose();
        // Tooltips from the map mods reach 800
        graphics.pose().translate(0, 0, 900);
        graphics.pose().scale(1f / guiScale, 1f / guiScale, 1f);
        graphics.pose().translate(x, y, 0);
        graphics.pose().scale(scale, scale, 1f);
        try {
            drawBackground(graphics);
            Component title = Component.translatable("distortion.hyperspace_wormholes.card").withStyle(ChatFormatting.BOLD);
            graphics.drawString(font, title, TEXT_X, 6, CREAM, true);
            drawTypes(graphics, mark.types(), scale);
            graphics.drawString(font, DonutBoosts.getStarText(mark.stars()), TEXT_X, HEIGHT - 13, STARS, true);

            // scissors count up from the bottom of the window
            graphics.flush();
            RenderSystem.enableScissor(x, windowHeight - y - h, w, h);
            drawPokemon(graphics, font, mark.pokemon());
            graphics.flush();
            RenderSystem.disableScissor();
        } finally {
            graphics.pose().popPose();
        }
    }

    private static void drawBackground(GuiGraphics graphics) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        for (int y = 0; y < HEIGHT; y++) {
            double middle = y + 0.5;
            double dy = middle - Mth.clamp(middle, CORNER, HEIGHT - CORNER);
            int left = 0;
            while (left < CORNER && Mth.square(CORNER - left - 0.5) + dy * dy > CORNER * CORNER + 0.25) left++;
            int right = WIDTH - left;
            int slash = SLASH_X - y;
            graphics.blit(BACKGROUND, left, y, right - left, 1, left, y, right - left, 1, WIDTH, HEIGHT);
            graphics.fill(slash, y, right, y + 1, CREAM);
            graphics.fill(slash, y, slash + 1, y + 1, RIM);
        }
    }

    private static void drawTypes(GuiGraphics graphics, List<String> names, int scale) {
        List<ElementalType> types = names.stream().map(ElementalTypes::get).filter(Objects::nonNull).toList();
        boolean small = names.size() > 4;
        int orbScale = Math.max(1, small ? scale / 4 : scale / 2);
        int spacing = ORB * orbScale + (small ? 0 : 2 * scale);
        for (int i = 0; i < types.size(); i++) {
            graphics.pose().pushPose();
            graphics.pose().scale(1f / scale, 1f / scale, 1f);
            graphics.pose().translate(TEXT_X * scale + i % 8 * spacing, TYPES_Y * scale + i / 8 * spacing, 0);
            graphics.pose().scale(orbScale, orbScale, 1f);
            int u = ORB * types.get(i).getTextureXMultiplier();
            graphics.blit(ORBS, 0, 0, u, 0f, ORB, ORB, ORB * ORBS_IN_TEXTURE, ORB);
            graphics.pose().popPose();
        }
    }

    private static void drawPokemon(GuiGraphics graphics, Font font, List<String> pokemon) {
        List<String> shown = pokemon.subList(0, Math.min(pokemon.size(), MAX_SHOWN));
        if (shown.isEmpty()) shown = List.of("");
        if (shown.size() <= TOP_ROW_SIZE) {
            drawRow(graphics, font, shown, CELLS_RIGHT - (TOP_ROW_SIZE - shown.size()) * CELL_WIDTH / 2f, ONLY_ROW_FEET);
        } else {
            drawRow(graphics, font, shown.subList(0, TOP_ROW_SIZE), CELLS_RIGHT, TOP_ROW_FEET);
            drawRow(graphics, font, shown.subList(TOP_ROW_SIZE, shown.size()), CELLS_RIGHT, BOTTOM_ROW_FEET);
        }
    }

    private static void drawRow(GuiGraphics graphics, Font font, List<String> row, float right, int feet) {
        for (int i = 0; i < row.size(); i++) {
            float middle = right - (row.size() - i - 0.5f) * CELL_WIDTH;
            drawModel(graphics, font, row.get(i), middle, feet);
        }
    }

    private static void drawModel(GuiGraphics graphics, Font font, String pokemon, float middle, int feet) {
        if (models.size() > MAX_LOADED && !models.containsKey(pokemon)) models.clear();
        List<String> words = List.of(pokemon.split(" "));
        CardModel model = models.computeIfAbsent(pokemon, key -> CardModel.of(words.getFirst(), words.subList(1, words.size())));
        if (model != null) {
            ResourceLocation id = ResourceLocation.parse(words.getFirst());
            PokedexEntryProgress knowledge = CobblemonClient.INSTANCE.getClientPokedexData().getHighestKnowledgeForSpecies(id);
            model.draw(graphics, middle, feet, MODEL_WIDTH, MODEL_HEIGHT, knowledge == PokedexEntryProgress.UNREGISTERED ? SILHOUETTE : 0);
            return;
        }

        Component question = Component.literal("?").withStyle(ChatFormatting.BOLD);
        graphics.pose().pushPose();
        graphics.pose().translate(middle, feet, 0);
        graphics.pose().scale(3, 3, 1f);
        graphics.drawString(font, question, -(font.width(question) - 1) / 2, -7, SILHOUETTE, false);
        graphics.pose().popPose();
    }
}
