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
import net.minecraft.client.resources.language.I18n;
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

/** Asks a player which H&W mode they want. */
public final class ModeScreen extends Screen {
    private static final String KEY = "mode.hyperspace_wormholes.";
    private static final int LINES = 2, MAX_COLUMN = 240, NAME_GAP = 3, LINE_GAP = 2, BOTTOM = 46, PLATE_PAD = 5, PLATE_STEPS = 3;
    private static final int TITLE_BOTTOM = 16, ART_GAP = 6, BAND_PAD = 8, SIDE_MARGIN = 10;
    private static final float[] TEXT_SCALES = {1f, 0.75f, 0.6f};
    private static final int BOLT_CLEAR = 10;
    private static final int TEXT = 0xE0E0E0, DIM_TEXT = 0x9A9A9A, NOTE = 0xA8A8A8, TITLE = 0xFFFFFF;
    private static boolean pending;

    private final ModeStage stage = new ModeStage();
    private final long openedAt = Util.getMillis();
    private HwMode selected = HwMode.STANDARD;
    private @Nullable HwMode hovered, lastLogged;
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
        int bandTop = ModeStage.bandTop(0, height);
        int room = height - BOTTOM - bandTop - 2 * BAND_PAD;
        layOutColumns(bandTop);
        for (float scale : TEXT_SCALES) {
            textScale = scale;
            if (textHeight() <= room) break;
        }
        textTop = bandTop + BAND_PAD;
        stage.frame(TITLE_BOTTOM, bandTop - ART_GAP);
        int bandBottom = textTop + textHeight() + BAND_PAD;
        stage.bandEnds(bandBottom, bandBottom);
        noHoverFrom = bandBottom;
        addRenderableWidget(Button.builder(Component.translatable(KEY + "confirm"), b -> confirm())
                .bounds(width / 2 - 60, height - 26, 120, 20).build());
    }

    private List<FormattedCharSequence> lines(HwMode mode, boolean colour) {
        List<FormattedCharSequence> all = new ArrayList<>();
        for (int i = 1; i <= LINES; i++) {
            String key = mode.translationKey() + ".line" + i;
            if (!I18n.exists(key)) continue;
            Component line = Component.translatable(key);
            if (!colour) line = Component.literal(ChatFormatting.stripFormatting(line.getString()));
            all.addAll(font.split(line, Math.round(columns[mode == HwMode.STANDARD ? 0 : 1] / textScale)));
            all.add(null);
        }
        all.remove(all.size() - 1);
        return all;
    }

    private void layOutColumns(int bandTop) {
        int nearest = width, furthest = 0;
        float reach = ModeStage.pushReach(width);
        for (int row = bandTop; row < height; row++) {
            nearest = Math.min(nearest, ModeStage.boltX(0, width, height, row, -reach));
            furthest = Math.max(furthest, ModeStage.boltX(0, width, height, row, reach));
        }
        int[][] spans = {{SIDE_MARGIN, nearest - BOLT_CLEAR}, {furthest + BOLT_CLEAR, width - SIDE_MARGIN}};
        int shared = Math.max(60, Math.min(MAX_COLUMN, Math.min(spans[0][1] - spans[0][0], spans[1][1] - spans[1][0])));
        for (int i = 0; i < 2; i++) {
            centres[i] = (spans[i][0] + spans[i][1]) / 2;
            columns[i] = shared;
        }
    }

    private int textHeight() {
        return font.lineHeight + NAME_GAP + Math.max(linesHeight(HwMode.STANDARD), linesHeight(HwMode.PROGRESSION));
    }

    private float lineStep() {
        return font.lineHeight * textScale;
    }

    private int linesHeight(HwMode mode) {
        float height = 0;
        for (FormattedCharSequence line : lines(mode, true)) height += line == null ? LINE_GAP : lineStep();
        return Math.round(height);
    }

    private int columnCentre(HwMode mode) {
        return centres[mode == HwMode.STANDARD ? 0 : 1];
    }

    private HwMode shown(int mouseX, int mouseY) {
        hovered = null;
        if (movedSincePick && mouseX >= 0 && mouseX < width && mouseY >= 0 && mouseY < noHoverFrom) {
            hovered = stage.sideAt(mouseX, mouseY);
        }
        HwMode shown = hovered != null ? hovered : selected;
        if (shown != lastLogged) {
            lastLogged = shown;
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
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        HwMode shown = shown(mouseX, mouseY);
        stage.draw(g, 0, 0, width, height, shown, (Util.getMillis() - openedAt) / 1000f, mouseX, mouseY);

        int titleWidth = font.width(title);
        plate(g, width / 2 - titleWidth / 2 - PLATE_PAD - 2, 1, width / 2 + titleWidth / 2 + PLATE_PAD + 2, 4 + font.lineHeight + 3);
        g.drawCenteredString(font, title, width / 2, 5, TITLE);

        for (HwMode mode : HwMode.values()) {
            int centre = columnCentre(mode);
            Component name = Component.translatable(mode.translationKey());
            if (mode == selected) name = name.copy().withStyle(ChatFormatting.YELLOW, ChatFormatting.UNDERLINE);
            else if (mode != shown) name = name.copy().withStyle(ChatFormatting.GRAY);
            int nameTop = textTop + (textHeight() - (font.lineHeight + NAME_GAP + linesHeight(mode))) / 2;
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
        plate(g, width / 2 - noteWidth / 2 - PLATE_PAD - 2, height - 41, width / 2 + noteWidth / 2 + PLATE_PAD + 2, height - 28);
        g.drawCenteredString(font, note, width / 2, height - 38, NOTE);
        super.render(g, mouseX, mouseY, partialTick);
    }

    private static void plate(GuiGraphics g, int x0, int y0, int x1, int y1) {
        for (int i = 0; i < PLATE_STEPS; i++) {
            int left = x0 + i * 2, top = y0 + i * 2, right = x1 - i * 2, bottom = y1 - i * 2;
            if (right - left < 6 || bottom - top < 6) break;
            int colour = (i == 0 ? 0x50 : 0x48) << 24 | 0x05040A;
            g.fill(left + 2, top, right - 2, bottom, colour);
            g.fill(left, top + 2, left + 2, bottom - 2, colour);
            g.fill(right - 2, top + 2, right, bottom - 2, colour);
        }
    }
}
