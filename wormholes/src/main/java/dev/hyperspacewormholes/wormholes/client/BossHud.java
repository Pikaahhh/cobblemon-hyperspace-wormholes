package dev.hyperspacewormholes.wormholes.client;

import com.cobblemon.mod.common.client.*;
import com.cobblemon.mod.common.client.render.RenderHelperKt;
import com.google.common.collect.ImmutableMap;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.hyperspacewormholes.wormholes.client.cinematic.*;
import dev.hyperspacewormholes.wormholes.network.BossHudPayload;
import java.util.*;
import kotlin.Pair;
import net.minecraft.client.*;
import net.minecraft.client.gui.*;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.*;

public final class BossHud {
    private static final int BAR_WIDTH = 182, BAR_HEIGHT = 8, BAR_TOP = 13;
    private static final int MIN_WIDTH = 80;
    private static final int SIDE_ROOM = 156;
    // Names already start 3 pixels down
    private static final int STACK_GAP = -2;
    private static final int NAME_TOP = 3;
    private static final int NAME_BASELINE = 7;
    private static final int LEVEL_GAP = 4;
    private static final int GLYPH_HEIGHT = 7;
    private static final int STATUS_WIDTH = 37, STATUS_HEIGHT = 7;
    private static final int STATUS_VISIBLE_WIDTH = 24;
    private static final int STATUS_GAP = 4;
    private static final int STATUS_TEXT_LEFT = 3;
    private static final int BOX_HEIGHT = 11, BOX_GAP = 3;
    private static final int BOX_BORDER = 2, BOX_TEXT_LEFT = 3;
    private static final int OUTLINE = 0x2F2F2F;
    private static final int EMPTY = 0x676767;
    private static final int TRAIL = 0xC30000;
    private static final int TEXT = 0xFFFFFF;
    private static final int BOX_EDGE = 0x8D8D8D, BOX_FILL = 0x676767;
    private static final int SLANT = (BAR_HEIGHT - 1) / 2;
    private static final float YELLOW_BELOW = 0.5f, RED_BELOW = 0.2f;
    private static final float HP_SHADE = 0.8f, HP_BLUE = 0.27f;
    private static final float HP_MIN_SPEED = 0.3f, HP_EASE_RATE = 7.5f;
    private static final float TRAIL_MIN_SPEED = 0.15f, TRAIL_EASE_RATE = 2.5f;
    private static final float TRAIL_WAIT = 0.45f;
    private static final float FADE_SPEED = 4f;
    private static final float MIN_ALPHA = 0.05f;
    private static final Set<String> STATUSES = Set.of("par", "brn", "psn", "tox", "slp", "frz");
    private static final Map<String, String> STATS = ImmutableMap.of("atk", "ATK", "def", "DEF", "spa", "SPA", "spd", "SPD",
            "spe", "SPE", "accuracy", "ACC", "evasion", "EVA");
    private static final Style LARGE = Style.EMPTY.withFont(CobblemonResources.INSTANCE.getDEFAULT_LARGE()).withBold(true);
    private static final Map<Integer, Bar> BARS = new LinkedHashMap<>();

    // Scale is how many real pixels one of the GUI has
    private record Layout(int scale, int left, int width) {
        float getCentre() {
            return left + (width + SLANT) / 2f;
        }
    }

    private static final class Bar {
        BossHudPayload payload;
        boolean shown;
        float displayedHp;
        float trail;
        float trailWait;
        float visibility;

        void animate(float dt, boolean inBattle) {
            visibility = Mth.clamp(visibility + (shown && inBattle ? dt : -dt) * FADE_SPEED, 0f, 1f);
            displayedHp = easeHp(displayedHp, getHp(), dt);
            trailWait -= dt;
            if (trailWait <= 0f) trail = ease(trail, displayedHp, TRAIL_MIN_SPEED, TRAIL_EASE_RATE, dt);
            trail = Math.max(trail, displayedHp);
        }

        private float getHp() {
            return Mth.clamp(payload.hp(), 0f, 1f);
        }

        void receive(BossHudPayload next) {
            boolean isHit = payload != null && next.hp() < payload.hp();
            boolean isNewForm = payload != null && !next.name().equals(payload.name());
            boolean isNew = !shown && visibility <= 0f;
            payload = next;
            shown = true;
            // Otherwise it'd slide down from the last boss's or form's HP
            if (isNew || isNewForm) displayedHp = trail = getHp();
            else if (isHit) trailWait = TRAIL_WAIT;
        }
    }

    public static void register() {
        WormholesClient.onDisconnect(() -> BARS.clear());
    }

    public static void receive(BossHudPayload payload) {
        if (!payload.shown()) {
            Bar hidden = BARS.get(payload.entityId());
            if (hidden != null) hidden.shown = false;
            return;
        }
        BARS.computeIfAbsent(payload.entityId(), id -> new Bar()).receive(payload);
    }

    static float easeHp(float from, float to, float dt) {
        return ease(from, to, HP_MIN_SPEED, HP_EASE_RATE, dt);
    }

    private static float ease(float from, float to, float minSpeed, float rate, float dt) {
        return Mth.approach(from, to, Math.max(minSpeed, Math.abs(to - from) * rate) * dt);
    }

    static boolean isUiHidden() {
        return Minecraft.getInstance().options.hideGui || BossTransition.hidesUi() || UltraBurstCinematic.isShowing()
                || Cinematics.isShowing();
    }

    public static boolean isShowing() {
        return CobblemonClient.INSTANCE.getBattle() != null && BARS.values().stream().anyMatch(bar -> bar.shown);
    }

    public static boolean draw(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        float dt = mc.isPaused() ? 0f : delta.getRealtimeDeltaTicks() / 20f;
        boolean inBattle = CobblemonClient.INSTANCE.getBattle() != null;
        for (Bar bar : BARS.values()) bar.animate(dt, inBattle);
        BARS.values().removeIf(bar -> bar.visibility <= 0f && !bar.shown);
        if (BARS.values().stream().noneMatch(bar -> bar.visibility > 0f)) return false;
        if (isUiHidden()) return true;

        int scale = Math.max(1, (int) mc.getWindow().getGuiScale());
        int width = Math.max(MIN_WIDTH, Math.min(BAR_WIDTH, g.guiWidth() - 2 * SIDE_ROOM));
        int left = (g.guiWidth() - width - SLANT) / 2;
        Layout layout = new Layout(scale, left, width);
        int top = 0;
        for (Bar bar : BARS.values()) {
            if (bar.visibility <= 0f) continue;
            List<List<Component>> boxes = getStatBoxes(mc.font, bar.payload, width + SLANT);
            if (bar.visibility >= MIN_ALPHA) {
                g.pose().pushPose();
                g.pose().translate(0, top, 0);
                drawBoss(g, mc.font, layout, bar, boxes);
                g.pose().popPose();
            }
            top += getHeight(boxes) + STACK_GAP;
        }
        return true;
    }

    private static void drawBoss(GuiGraphics g, Font font, Layout layout, Bar bar, List<List<Component>> boxes) {
        int alpha = Math.round(bar.visibility * 255f) << 24;
        g.pose().pushPose();
        g.pose().scale(1f / layout.scale, 1f / layout.scale, 1f);
        drawBar(g, layout, alpha, bar);
        drawPercentage(g, font, layout, alpha, bar);
        g.pose().popPose();
        drawTitle(g, font, layout, bar.payload, alpha);
        drawStatBoxes(g, font, boxes, layout.getCentre(), alpha);
    }

    private static int getHeight(List<List<Component>> boxes) {
        int height = BAR_TOP + BAR_HEIGHT;
        if (boxes.isEmpty()) return height;
        return height + BOX_GAP + 1 + boxes.size() * (BOX_HEIGHT - 1);
    }

    private static void drawBar(GuiGraphics g, Layout layout, int alpha, Bar bar) {
        int scale = layout.scale;
        Pair<Float, Float> redGreen = RenderHelperKt.getDepletableRedGreen(bar.displayedHp, YELLOW_BELOW, RED_BELOW);
        int red = toChannel(redGreen.getFirst() * HP_SHADE);
        int green = toChannel(redGreen.getSecond() * HP_SHADE);
        int hpColour = alpha | red << 16 | green << 8 | toChannel(HP_BLUE);
        int least = bar.payload.hp() > 0f ? 1 : 0;
        for (int row = 0; row < BAR_HEIGHT; row++) {
            int x0 = (layout.left + (BAR_HEIGHT - 1 - row) / 2) * scale;
            int x1 = x0 + layout.width * scale;
            int y0 = (BAR_TOP + row) * scale;
            int y1 = y0 + scale;
            if (row == 0 || row == BAR_HEIGHT - 1) {
                g.fill(x0, y0, x1, y1, alpha | OUTLINE);
                continue;
            }
            int inner0 = x0 + scale, inner1 = x1 - scale;
            float hpEnd = inner0 + Math.max(bar.displayedHp * (inner1 - inner0), least);
            float trailEnd = Math.max(inner0 + bar.trail * (inner1 - inner0), hpEnd);
            g.fill(x0, y0, inner0, y1, alpha | OUTLINE);
            g.fill(inner1, y0, x1, y1, alpha | OUTLINE);
            fillBetween(g, inner0, Mth.floor(hpEnd), y0, y1, hpColour);
            fillBetween(g, Mth.floor(hpEnd) + 1, Mth.floor(trailEnd), y0, y1, alpha | TRAIL);
            fillBetween(g, Mth.floor(trailEnd) + 1, inner1, y0, y1, alpha | EMPTY);
            for (int x : new int[]{Mth.floor(hpEnd), Mth.floor(trailEnd)}) {
                float hpPart = Mth.clamp(hpEnd - x, 0f, 1f);
                float trailPart = Mth.clamp(trailEnd - x, 0f, 1f) - hpPart;
                int behind = FastColor.ARGB32.lerp(hpPart < 1f ? trailPart / (1f - hpPart) : 0f, alpha | EMPTY, alpha | TRAIL);
                fillBetween(g, x, Math.min(x + 1, inner1), y0, y1, FastColor.ARGB32.lerp(hpPart, behind, hpColour));
            }
        }
    }

    private static void fillBetween(GuiGraphics g, int x0, int x1, int y0, int y1, int colour) {
        if (x0 < x1) g.fill(x0, y0, x1, y1, colour);
    }

    private static int toChannel(float value) {
        return Mth.clamp(Math.round(value * 255f), 0, 255);
    }

    private static void drawPercentage(GuiGraphics g, Font font, Layout layout, int alpha, Bar bar) {
        int scale = layout.scale;
        int least = bar.payload.hp() > 0f ? 1 : 0;
        String text = Mth.clamp(Mth.ceil(bar.displayedHp * 100f - 0.001f), least, 100) + "%";
        int inside = (BAR_HEIGHT - 2) * scale;
        int textScale = Math.max(1, Math.min(scale - 1, inside / GLYPH_HEIGHT));
        int x = Math.round(layout.getCentre() * scale / textScale - font.width(text) / 2f);
        int y = Math.round(((BAR_TOP + 1) * scale + (inside - GLYPH_HEIGHT * textScale) / 2f) / textScale);
        g.pose().pushPose();
        g.pose().scale(textScale, textScale, 1f);
        g.drawString(font, text, x, y, alpha | TEXT, true);
        g.pose().popPose();
    }

    private static void drawTitle(GuiGraphics g, Font font, Layout layout, BossHudPayload payload, int alpha) {
        int scale = layout.scale;
        MutableComponent name = Component.literal(payload.name());
        if (Language.getInstance().has(payload.name())) name = Component.translatable(payload.name());
        name.withStyle(LARGE);
        Component level = Component.translatable("cobblemon.ui.lv").append(String.valueOf(payload.level()));
        String status = getStatus(payload);

        int levelScale = Math.max(1, scale / 2);
        int nameWidth = font.width(name);
        float levelWidth = font.width(level) * (levelScale / (float) scale);
        float total = nameWidth + LEVEL_GAP + levelWidth;
        if (!status.isEmpty()) total += STATUS_GAP + STATUS_VISIBLE_WIDTH;
        int x = Math.round(layout.getCentre() - total / 2f);
        g.drawString(font, name, x, NAME_TOP, alpha | TEXT, true);
        float levelX = (x + nameWidth + LEVEL_GAP) * scale / (float) levelScale;
        float levelY = (NAME_TOP + NAME_BASELINE) * scale / (float) levelScale - GLYPH_HEIGHT;
        g.pose().pushPose();
        g.pose().scale(1f / scale, 1f / scale, 1f);
        g.pose().scale(levelScale, levelScale, 1f);
        g.drawString(font, level, Math.round(levelX), Math.round(levelY), alpha | TEXT, true);
        g.pose().popPose();
        if (!status.isEmpty()) {
            drawStatus(g, font, status, Mth.ceil(x + nameWidth + LEVEL_GAP + levelWidth) + STATUS_GAP, alpha);
        }
    }

    private static String getStatus(BossHudPayload payload) {
        return Arrays.stream(payload.status().toLowerCase(Locale.ROOT).split(",")).map(String::trim)
                .filter(STATUSES::contains).findFirst().orElse("");
    }

    private static void drawStatus(GuiGraphics g, Font font, String status, int x, int alpha) {
        ResourceLocation icon = ResourceLocation.fromNamespaceAndPath("cobblemon",
                "textures/gui/battle/battle_status_" + status + ".png");
        RenderSystem.enableBlend();
        g.setColor(1f, 1f, 1f, (alpha >>> 24) / 255f);
        // The picture has two badges next to each other and this is the right one
        g.blit(icon, x, NAME_TOP + 1, STATUS_WIDTH, 0, STATUS_WIDTH, STATUS_HEIGHT, STATUS_WIDTH * 2, STATUS_HEIGHT);
        g.setColor(1f, 1f, 1f, 1f);
        RenderSystem.disableBlend();
        Component label = Component.translatable("cobblemon.ui.status." + status).withStyle(LARGE);
        g.drawString(font, label, x + STATUS_TEXT_LEFT, NAME_TOP, alpha | TEXT, false);
    }

    private static List<List<Component>> getStatBoxes(Font font, BossHudPayload payload, int room) {
        List<List<Component>> rows = new ArrayList<>();
        STATS.forEach((stat, label) -> {
            int stage = payload.stages().getOrDefault(stat, 0);
            if (stage == 0) return;
            Component name = Component.translatableWithFallback("gui.battle.mega_showdown.stat." + stat, label);
            Component box = Component.translatableWithFallback("gui.battle.mega_showdown.stat", "%s %s", name,
                    (stage > 0 ? "+" : "") + stage).setStyle(LARGE);
            boolean full = rows.isEmpty() || getRowWidth(font, rows.getLast()) + getBoxWidth(font, box) - 1 > room;
            if (full) rows.add(new ArrayList<>());
            rows.getLast().add(box);
        });
        return rows;
    }

    private static int getBoxWidth(Font font, Component text) {
        return font.width(text) + BOX_TEXT_LEFT + BOX_BORDER;
    }

    private static int getRowWidth(Font font, List<Component> row) {
        return 1 + row.stream().mapToInt(box -> getBoxWidth(font, box) - 1).sum();
    }

    private static void drawStatBoxes(GuiGraphics g, Font font, List<List<Component>> rows, float centre, int alpha) {
        int y = BAR_TOP + BAR_HEIGHT + BOX_GAP;
        for (List<Component> row : rows) {
            int x = Math.round(centre - getRowWidth(font, row) / 2f);
            for (Component text : row) {
                int width = getBoxWidth(font, text);
                g.fill(x, y, x + width, y + BOX_HEIGHT, alpha | BOX_EDGE);
                g.fill(x + BOX_BORDER, y + BOX_BORDER, x + width - BOX_BORDER, y + BOX_HEIGHT - BOX_BORDER, alpha | BOX_FILL);
                g.renderOutline(x, y, width, BOX_HEIGHT, alpha | OUTLINE);
                g.drawString(font, text, x + BOX_TEXT_LEFT, y + 1, alpha | TEXT, false);
                x += width - 1;
            }
            y += BOX_HEIGHT - 1;
        }
    }
}
