package dev.hyperspacewormholes.wormholes.client;

import com.cobblemon.mod.common.client.CobblemonClient;
import com.cobblemon.mod.common.client.CobblemonResources;
import com.cobblemon.mod.common.client.render.RenderHelperKt;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.hyperspacewormholes.wormholes.client.cinematic.Cinematics;
import dev.hyperspacewormholes.wormholes.client.cinematic.UltraBurstCinematic;
import dev.hyperspacewormholes.wormholes.network.BossHudPayload;
import kotlin.Pair;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Draws the boss HP bars, in the style of Cobblemon's battle tiles. */
public final class BossHud {
    private static final int BAR_WIDTH = 182, BAR_HEIGHT = 8, BAR_TOP = 13, NAME_TOP = 3, LEVEL_GAP = 4, SIDE_ROOM = 156;
    private static final int GLYPH_HEIGHT = 7, MIN_WIDTH = 80;
    private static final int NAME_BASELINE = 7, STATUS_WIDTH = 37, STATUS_HEIGHT = 7, STATUS_SHOWN = 24, STATUS_GAP = 4;
    private static final Set<String> STATUSES = Set.of("par", "brn", "psn", "tox", "slp", "frz");
    private static final int OUTLINE = 0x2F2F2F, EMPTY = 0x676767, TEXT = 0xFFFFFF;
    private static final int BOX_HEIGHT = 11, BOX_GAP = 3, BOX_EDGE = 0x8D8D8D, BOX_FILL = 0x676767;
    private static final float MIN_SPEED = 0.15f, EASE_RATE = 2.5f, FADE_SPEED = 4f, MIN_ALPHA = 0.05f;
    private static final String[] STATS = {"atk", "def", "spa", "spd", "spe", "accuracy", "evasion"};
    private static final String[] STAT_LABELS = {"ATK", "DEF", "SPA", "SPD", "SPE", "ACC", "EVA"};
    private static final Style LARGE = Style.EMPTY
            .withFont(CobblemonResources.INSTANCE.getDEFAULT_LARGE()).withBold(true);
    private static final int STACK_GAP = -2;

    private static final class Bar {
        BossHudPayload payload;
        boolean shown;
        float display, visibility;

        Bar(BossHudPayload payload) {
            this.payload = payload;
            this.display = Mth.clamp(payload.hp(), 0f, 1f);
        }
    }

    private static final Map<Integer, Bar> bars = new LinkedHashMap<>();

    private BossHud() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener(ClientPlayerNetworkEvent.LoggingOut.class, event -> reset());
    }

    public static void receive(BossHudPayload payload) {
        Bar bar = bars.get(payload.entityId());
        if (!payload.shown()) {
            if (bar != null) bar.shown = false;
            return;
        }
        if (bar == null) {
            bar = new Bar(payload);
            bars.put(payload.entityId(), bar);
        } else if (!bar.shown && bar.visibility <= 0f) {
            bar.display = Mth.clamp(payload.hp(), 0f, 1f);
        }
        bar.payload = payload;
        bar.shown = true;
    }

    public static boolean hidesOpponentTiles() {
        if (CobblemonClient.INSTANCE.getBattle() == null) return false;
        for (Bar bar : bars.values()) if (bar.shown) return true;
        return false;
    }

    private static void reset() {
        bars.clear();
    }

    public static boolean draw(GuiGraphics g, DeltaTracker delta) {
        if (bars.isEmpty()) return false;
        Minecraft mc = Minecraft.getInstance();
        float dt = mc.isPaused() ? 0f : delta.getRealtimeDeltaTicks() / 20f;
        boolean inBattle = CobblemonClient.INSTANCE.getBattle() != null;
        if (!animate(dt, inBattle)) return false;
        if (mc.options.hideGui || BossTransition.hidesUi() || UltraBurstCinematic.isShowing() || Cinematics.isShowing()) {
            return true;
        }
        int scale = Math.max(1, (int) mc.getWindow().getGuiScale());
        int screenWidth = g.guiWidth();
        int width = Math.max(MIN_WIDTH, Math.min(BAR_WIDTH, screenWidth - 2 * SIDE_ROOM));
        int slant = (BAR_HEIGHT - 1) / 2;
        int left = (screenWidth - width - slant) / 2;
        float centre = left + (width + slant) / 2f;
        int top = 0;
        for (Bar bar : bars.values()) {
            if (bar.visibility <= 0f) continue;
            BossHudPayload payload = bar.payload;
            int bottom = stagesBottom(mc.font, payload, width + slant);
            if (bar.visibility >= MIN_ALPHA) {
                int alpha = Math.round(bar.visibility * 255f) << 24;
                g.pose().pushPose();
                g.pose().translate(0, top, 0);
                g.pose().pushPose();
                g.pose().scale(1f / scale, 1f / scale, 1f);
                drawBar(g, scale, left, width, alpha, payload.hp() > 0f, bar.display);
                drawPercentage(g, mc.font, scale, centre, alpha, payload.hp() > 0f, bar.display);
                g.pose().popPose();
                drawTitle(g, mc.font, scale, payload, centre, alpha);
                drawStages(g, mc.font, payload, centre, width + slant, alpha);
                g.pose().popPose();
            }
            top += bottom + STACK_GAP;
        }
        return true;
    }

    private static boolean animate(float dt, boolean inBattle) {
        boolean anyVisible = false;
        for (Iterator<Bar> it = bars.values().iterator(); it.hasNext(); ) {
            Bar bar = it.next();
            bar.visibility = Mth.clamp(bar.visibility + (bar.shown && inBattle ? dt : -dt) * FADE_SPEED, 0f, 1f);
            float target = Mth.clamp(bar.payload.hp(), 0f, 1f);
            float gap = target - bar.display;
            float step = Math.max(MIN_SPEED, Math.abs(gap) * EASE_RATE) * dt;
            bar.display = Math.abs(gap) <= step ? target : bar.display + Math.signum(gap) * step;
            if (bar.visibility <= 0f) {
                if (!bar.shown) it.remove();
                continue;
            }
            anyVisible = true;
        }
        return anyVisible;
    }

    private static void drawBar(GuiGraphics g, int scale, int left, int width, int alpha, boolean alive, float display) {
        Pair<Float, Float> redGreen = RenderHelperKt.getDepletableRedGreen(display, 0.5f, 0.2f);
        int hp = alpha | channel(redGreen.getFirst() * 0.8f) << 16 | channel(redGreen.getSecond() * 0.8f) << 8 | channel(0.27f);
        int outline = alpha | OUTLINE, empty = alpha | EMPTY;
        for (int row = 0; row < BAR_HEIGHT; row++) {
            int x0 = (left + slantOffset(row)) * scale, x1 = x0 + width * scale;
            int y0 = (BAR_TOP + row) * scale, y1 = y0 + scale;
            if (row == 0 || row == BAR_HEIGHT - 1) {
                g.fill(x0, y0, x1, y1, outline);
                continue;
            }
            int inner0 = x0 + scale, inner1 = x1 - scale;
            int filled = Math.round(display * (inner1 - inner0));
            if (alive) filled = Math.max(filled, 1);
            int split = inner0 + filled;
            g.fill(x0, y0, inner0, y1, outline);
            g.fill(inner1, y0, x1, y1, outline);
            if (split > inner0) g.fill(inner0, y0, split, y1, hp);
            if (split < inner1) g.fill(split, y0, inner1, y1, empty);
        }
    }

    private static void drawPercentage(GuiGraphics g, Font font, int scale, float centre, int alpha, boolean alive, float display) {
        int percent = Mth.clamp(Mth.ceil(display * 100f - 0.001f), 0, 100);
        if (alive) percent = Math.max(percent, 1);
        String text = percent + "%";
        int inside = (BAR_HEIGHT - 2) * scale;
        int textScale = Math.max(1, Math.min(scale - 1, inside / GLYPH_HEIGHT));
        int x = Math.round(centre * scale / textScale - font.width(text) / 2f);
        int y = Math.round(((BAR_TOP + 1) * scale + (inside - GLYPH_HEIGHT * textScale) / 2f) / textScale);
        g.pose().pushPose();
        g.pose().scale(textScale, textScale, 1f);
        g.drawString(font, text, x, y, alpha | TEXT, true);
        g.pose().popPose();
    }

    private static void drawTitle(GuiGraphics g, Font font, int scale, BossHudPayload payload, float centre, int alpha) {
        MutableComponent name = Language.getInstance().has(payload.name())
                ? Component.translatable(payload.name()) : Component.literal(payload.name());
        name.withStyle(LARGE);
        Component level = Component.translatable("cobblemon.ui.lv").append(String.valueOf(payload.level()));
        String status = majorStatus(payload.status());
        int levelScale = Math.max(1, scale / 2);
        int nameWidth = font.width(name);
        float levelWidth = font.width(level) * (levelScale / (float) scale);
        float badgeWidth = status != null ? STATUS_GAP + STATUS_SHOWN : 0;
        float total = nameWidth + LEVEL_GAP + levelWidth + badgeWidth;
        int x = Math.round(centre - total / 2f);
        g.drawString(font, name, x, NAME_TOP, alpha | TEXT, true);
        float levelX = (x + nameWidth + LEVEL_GAP) * scale / (float) levelScale;
        float levelY = (NAME_TOP + NAME_BASELINE) * scale / (float) levelScale - GLYPH_HEIGHT;
        g.pose().pushPose();
        g.pose().scale(1f / scale, 1f / scale, 1f);
        g.pose().scale(levelScale, levelScale, 1f);
        g.drawString(font, level, Math.round(levelX), Math.round(levelY), alpha | TEXT, true);
        g.pose().popPose();
        if (status == null) return;
        int badgeX = Mth.ceil(x + nameWidth + LEVEL_GAP + levelWidth) + STATUS_GAP;
        ResourceLocation texture = ResourceLocation.fromNamespaceAndPath("cobblemon", "textures/gui/battle/battle_status_" + status + ".png");
        RenderSystem.enableBlend();
        g.setColor(1f, 1f, 1f, (alpha >>> 24) / 255f);
        g.blit(texture, badgeX, NAME_TOP + 1, STATUS_WIDTH, 0, STATUS_WIDTH, STATUS_HEIGHT, STATUS_WIDTH * 2, STATUS_HEIGHT);
        g.setColor(1f, 1f, 1f, 1f);
        RenderSystem.disableBlend();
        g.drawString(font, Component.translatable("cobblemon.ui.status." + status).withStyle(LARGE), badgeX + 3, NAME_TOP,
                alpha | TEXT, false);
    }

    private static @Nullable String majorStatus(@Nullable String statuses) {
        if (statuses == null) return null;
        for (String part : statuses.toLowerCase(Locale.ROOT).split(",")) {
            String status = part.trim();
            if (STATUSES.contains(status)) return status;
        }
        return null;
    }

    private static List<Component> boxes(BossHudPayload payload) {
        List<Component> boxes = new ArrayList<>();
        for (int i = 0; i < STATS.length; i++) {
            Integer stage = payload.stages().get(STATS[i]);
            if (stage == null || stage == 0) continue;
            Component label = Component.translatableWithFallback("gui.battle.mega_showdown.stat." + STATS[i], STAT_LABELS[i]);
            MutableComponent text = Component.translatableWithFallback("gui.battle.mega_showdown.stat", "%s %s", label,
                    stage > 0 ? "+" + stage : String.valueOf(stage));
            boxes.add(text.setStyle(LARGE));
        }
        return boxes;
    }

    private static int stagesBottom(Font font, BossHudPayload payload, int room) {
        List<Component> boxes = boxes(payload);
        int y = BAR_TOP + BAR_HEIGHT, from = 0;
        if (!boxes.isEmpty()) y += BOX_GAP + 1;
        while (from < boxes.size()) {
            int to = from, rowWidth = 1;
            while (to < boxes.size() && (to == from || rowWidth + boxWidth(font, boxes.get(to)) - 1 <= room)) {
                rowWidth += boxWidth(font, boxes.get(to)) - 1;
                to++;
            }
            from = to;
            y += BOX_HEIGHT - 1;
        }
        return y;
    }

    private static void drawStages(GuiGraphics g, Font font, BossHudPayload payload, float centre, int room, int alpha) {
        List<Component> boxes = boxes(payload);
        int y = BAR_TOP + BAR_HEIGHT + BOX_GAP;
        int from = 0;
        while (from < boxes.size()) {
            int to = from, rowWidth = 1;
            while (to < boxes.size() && (to == from || rowWidth + boxWidth(font, boxes.get(to)) - 1 <= room)) {
                rowWidth += boxWidth(font, boxes.get(to)) - 1;
                to++;
            }
            int x = Math.round(centre - rowWidth / 2f);
            for (int i = from; i < to; i++) x += drawBox(g, font, boxes.get(i), x, y, alpha) - 1;
            from = to;
            y += BOX_HEIGHT - 1;
        }
    }

    private static int boxWidth(Font font, Component text) {
        return font.width(text) + 5;
    }

    private static int drawBox(GuiGraphics g, Font font, Component text, int x, int y, int alpha) {
        int width = boxWidth(font, text);
        g.fill(x, y, x + width, y + BOX_HEIGHT, alpha | BOX_EDGE);
        g.fill(x + 2, y + 2, x + width - 2, y + BOX_HEIGHT - 2, alpha | BOX_FILL);
        g.renderOutline(x, y, width, BOX_HEIGHT, alpha | OUTLINE);
        g.drawString(font, text, x + 3, y + 1, alpha | TEXT, false);
        return width;
    }

    private static int slantOffset(int row) {
        return (BAR_HEIGHT - 1 - row) / 2;
    }

    private static int channel(float value) {
        return Mth.clamp(Math.round(value * 255f), 0, 255);
    }
}
