package dev.hyperspacewormholes.wormholes.client;

import dev.hyperspacewormholes.Packets;
import dev.hyperspacewormholes.wormholes.Wormholes;
import dev.hyperspacewormholes.wormholes.client.render.ModeStage;
import dev.hyperspacewormholes.wormholes.modes.HwMode;
import dev.hyperspacewormholes.wormholes.network.ModeChoicePayload;
import dev.hyperspacewormholes.wormholes.network.ModePromptPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * The H&W mode screen, shown when the server says this player hasn't picked (ModePromptPayload), once nothing else is
 * on screen and no ride is under way. Standard's half is on the left and Progression's on the right (ModeStage), each
 * with its name and lines. Hovering a half previews it, clicking or the arrow keys pick it, and Confirm sends the pick
 * (ModeChoicePayload). Escape doesn't close it.
 */
public final class ModeScreen extends Screen {
    private static final String KEY = "mode.hyperspace_wormholes.";
    private static final int LINES = 2, MAX_COLUMN = 240, NAME_GAP = 3, LINE_GAP = 2, BOTTOM = 46, PAD = 5, STEPS = 3;
    private static final int TITLE_BOTTOM = 16, ART_GAP = 6, BAND_PAD = 8, SIDE = 10;
    private static final float[] TEXT_SCALES = {1f, 0.75f, 0.6f};
    private static final int BOLT_CLEAR = 10;
    private static final int TEXT = 0xE0E0E0, DIM_TEXT = 0x9A9A9A, NOTE = 0xA8A8A8, TITLE = 0xFFFFFF;
    private static boolean pending;

    private final ModeStage stage = new ModeStage();
    private final long openedAt = Util.getMillis();
    private HwMode selected = HwMode.STANDARD;
    private @Nullable HwMode hovered, shownLogged;
    private boolean movedSincePick;
    private int textTop, noHoverFrom;
    private final int[] centres = new int[2], columns = new int[2];
    private float textScale = 1;

    public ModeScreen() {
        super(Component.translatable(KEY + "title"));
    }

    public static void register(IEventBus modBus) {
        Packets.onClient(ModePromptPayload.TYPE, payload -> pending = true);
        NeoForge.EVENT_BUS.addListener(ClientPlayerNetworkEvent.LoggingOut.class, event -> pending = false);
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick(Minecraft.getInstance()));
        ModeStage.registerShader(modBus);
    }

    private static void tick(Minecraft mc) {
        if (!pending || mc.player == null || mc.level == null || mc.screen != null || mc.getOverlay() != null
                || RideClient.isActive() || RideClient.isCovered()) {
            return;
        }
        mc.setScreen(new ModeScreen());
    }

    @Override
    protected void init() {
        int bandTop = ModeStage.bandTop(0, height), room = height - BOTTOM - bandTop - 2 * BAND_PAD;
        columns(bandTop);
        for (float scale : TEXT_SCALES) {
            textScale = scale;
            if (textHeight() <= room) break;
        }
        textTop = bandTop + BAND_PAD;
        stage.frame(TITLE_BOTTOM, bandTop - ART_GAP);
        int end = textTop + textHeight() + BAND_PAD;
        stage.bandEnds(end, end);
        noHoverFrom = end;
        addRenderableWidget(Button.builder(Component.translatable(KEY + "confirm"), b -> confirm())
                .bounds(width / 2 - 60, height - 26, 120, 20).build());
    }

    /** A half's lines, wrapped, with null between them; in their own colours, or stripped of them for a grey half. */
    private List<FormattedCharSequence> lines(HwMode mode, boolean colour) {
        List<FormattedCharSequence> all = new ArrayList<>();
        for (int i = 1; i <= LINES; i++) {
            String key = mode.translationKey() + ".line" + i;
            if (!net.minecraft.client.resources.language.I18n.exists(key)) continue;   // a mode with fewer lines (Standard has one)
            Component line = Component.translatable(key);
            if (!colour) line = Component.literal(ChatFormatting.stripFormatting(line.getString()));
            all.addAll(font.split(line, Math.round(columns[mode == HwMode.STANDARD ? 0 : 1] / textScale)));
            all.add(null);
        }
        all.remove(all.size() - 1);
        return all;
    }

    /** Each half's text column, clear of the screen's edge and the bolt; both halves wrap to the same width. */
    private void columns(int bandTop) {
        int nearest = width, furthest = 0;
        float reach = ModeStage.pushReach(width);
        for (int row = bandTop; row < height; row++) {
            nearest = Math.min(nearest, ModeStage.boltX(0, width, height, row, -reach));
            furthest = Math.max(furthest, ModeStage.boltX(0, width, height, row, reach));
        }
        int[][] spans = {{SIDE, nearest - BOLT_CLEAR}, {furthest + BOLT_CLEAR, width - SIDE}};
        int shared = Math.max(60, Math.min(MAX_COLUMN, Math.min(spans[0][1] - spans[0][0], spans[1][1] - spans[1][0])));
        for (int i = 0; i < 2; i++) {
            centres[i] = (spans[i][0] + spans[i][1]) / 2;
            columns[i] = shared;
        }
    }

    /** The taller half's text height; both bands are this high and the shorter text is centred in its band. */
    private int textHeight() {
        return font.lineHeight + NAME_GAP + Math.max(rows(HwMode.STANDARD), rows(HwMode.PROGRESSION));
    }

    /** One small line's height on screen. */
    private float lineStep() {
        return font.lineHeight * textScale;
    }

    private int rows(HwMode mode) {
        float height = 0;
        for (FormattedCharSequence line : lines(mode, true)) height += line == null ? LINE_GAP : lineStep();
        return Math.round(height);
    }

    private int columnCentre(HwMode mode) {
        return centres[mode == HwMode.STANDARD ? 0 : 1];
    }

    /**
     * The half shown in colour: the hovered one while the pointer is over it above the Confirm strip, otherwise the picked
     * one. A pick by click or arrow key shows until the pointer moves again.
     */
    private HwMode shown(int mouseX, int mouseY) {
        hovered = null;
        if (movedSincePick && mouseX >= 0 && mouseX < width && mouseY >= 0 && mouseY < noHoverFrom) {
            hovered = stage.sideAt(mouseX, mouseY);
        }
        HwMode shown = hovered != null ? hovered : selected;
        if (shown != shownLogged) {
            shownLogged = shown;
            Wormholes.LOGGER.debug("Mode screen: {} in colour, {} grey (picked {}, hovering {})", shown,
                    shown == HwMode.STANDARD ? HwMode.PROGRESSION : HwMode.STANDARD, selected, hovered);
        }
        return shown;
    }

    @Override
    public void mouseMoved(double mouseX, double mouseY) {
        movedSincePick = true;
        super.mouseMoved(mouseX, mouseY);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) return true;
        HwMode side = stage.sideAt(mouseX, mouseY);
        if (side == null) return false;
        selected = side;
        movedSincePick = false;
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        if (key == GLFW.GLFW_KEY_LEFT) {
            selected = HwMode.STANDARD;
            movedSincePick = false;
            return true;
        }
        if (key == GLFW.GLFW_KEY_RIGHT) {
            selected = HwMode.PROGRESSION;
            movedSincePick = false;
            return true;
        }
        return super.keyPressed(key, scanCode, modifiers);
    }

    private void confirm() {
        var connection = Minecraft.getInstance().getConnection();
        if (connection != null && connection.hasChannel(ModeChoicePayload.TYPE)) PacketDistributor.sendToServer(new ModeChoicePayload(selected.id()));
        pending = false;
        onClose();
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // the picture covers the whole screen, so nothing is drawn behind it
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        HwMode shown = shown(mouseX, mouseY);
        stage.draw(g, 0, 0, width, height, shown, (Util.getMillis() - openedAt) / 1000f, mouseX, mouseY);

        int titleWidth = font.width(title);
        plate(g, width / 2 - titleWidth / 2 - PAD - 2, 1, width / 2 + titleWidth / 2 + PAD + 2, 4 + font.lineHeight + 3);
        g.drawCenteredString(font, title, width / 2, 5, TITLE);

        for (HwMode mode : HwMode.values()) {
            int centre = columnCentre(mode);
            Component name = Component.translatable(mode.translationKey());
            if (mode == selected) name = name.copy().withStyle(ChatFormatting.YELLOW, ChatFormatting.UNDERLINE);
            else if (mode != shown) name = name.copy().withStyle(ChatFormatting.GRAY);
            int nameTop = textTop + (textHeight() - (font.lineHeight + NAME_GAP + rows(mode))) / 2;
            g.drawCenteredString(font, name, centre, nameTop, TITLE);
            float y = nameTop + font.lineHeight + NAME_GAP;
            for (FormattedCharSequence line : lines(mode, mode == shown)) {
                if (line == null) {
                    y += LINE_GAP;
                    continue;
                }
                g.pose().pushPose();
                g.pose().translate(centre, y, 0);
                g.pose().scale(textScale, textScale, 1);
                g.drawString(font, line, -font.width(line) / 2, 0, mode == shown ? TEXT : DIM_TEXT);
                g.pose().popPose();
                y += lineStep();
            }
        }

        Component note = Component.translatable(KEY + "note");
        int noteWidth = font.width(note);
        plate(g, width / 2 - noteWidth / 2 - PAD - 2, height - 41, width / 2 + noteWidth / 2 + PAD + 2, height - 28);
        g.drawCenteredString(font, note, width / 2, height - 38, NOTE);
        super.render(g, mouseX, mouseY, partialTick);
    }

    /** A dark plate behind text whose edge fades in pixel steps. */
    private static void plate(GuiGraphics g, int x0, int y0, int x1, int y1) {
        for (int i = 0; i < STEPS; i++) {
            int a = x0 + i * 2, b = y0 + i * 2, c = x1 - i * 2, d = y1 - i * 2;
            if (c - a < 6 || d - b < 6) break;
            int colour = (i == 0 ? 0x50 : 0x48) << 24 | 0x05040A;
            g.fill(a + 2, b, c - 2, d, colour);
            g.fill(a, b + 2, a + 2, d - 2, colour);
            g.fill(c - 2, b + 2, c, d - 2, colour);
        }
    }
}
