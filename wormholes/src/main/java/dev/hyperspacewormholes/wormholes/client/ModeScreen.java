package dev.hyperspacewormholes.wormholes.client;

import dev.hyperspacewormholes.Packets;
import dev.hyperspacewormholes.wormholes.client.render.*;
import dev.hyperspacewormholes.wormholes.modes.HwMode;
import dev.hyperspacewormholes.wormholes.network.*;
import java.util.*;
import net.minecraft.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

public final class ModeScreen extends Screen {
    private record ModeText(List<List<FormattedCharSequence>> coloured, List<List<FormattedCharSequence>> plain,
                            int height) {}

    private static final String LANG_KEY = "mode.hyperspace_wormholes.";
    private static final int PARAGRAPHS = 2;
    private static final float[] TEXT_SCALES = {1f, 0.75f, 0.6f};
    private static final int MAX_TEXT_WIDTH = 240;
    private static final int MIN_TEXT_WIDTH = 60;
    private static final int SIDE_MARGIN = 10;
    private static final int BOLT_MARGIN = 10;
    private static final int NAME_GAP = 3;
    private static final int LINE_GAP = 2;
    private static final int BAND_PADDING = 8;
    private static final int ART_GAP = 6;
    private static final int TITLE_TOP = 1;
    private static final int TITLE_BOTTOM = 16;
    // These two are up from the bottom of the screen
    private static final int BAND_LIMIT = 46;
    private static final int NOTE_TOP = 41;
    private static final int NOTE_HEIGHT = 13;
    private static final int PLATE_PADDING = 7;
    private static final int PLATE_STEPS = 3;
    private static final int PLATE_STEP = 2;
    private static final int WHITE = 0xFFFFFF;
    private static final int TEXT_COLOUR = 0xE0E0E0;
    private static final int DIM_TEXT_COLOUR = 0x9A9A9A;
    private static final int NOTE_COLOUR = 0xA8A8A8;
    private static boolean isPending;

    private final ModeStage stage = new ModeStage();
    private final long openedAt = Util.getMillis();
    private final Map<HwMode, ModeText> texts = new EnumMap<>(HwMode.class);
    private HwMode selected = HwMode.STANDARD;
    private boolean movedSincePick;
    private int leftCentre;
    private int rightCentre;
    private int textWidth;
    private float textScale = 1;
    private int textTop;
    private int textHeight;
    private int bandEnd;

    public ModeScreen() {
        super(Component.translatable(LANG_KEY + "title"));
    }

    public static void register(IEventBus modBus) {
        Packets.onClient(ModePromptPayload.TYPE, payload -> isPending = true);
        WormholesClient.onDisconnect(() -> isPending = false);
        WormholesClient.onTick(ModeScreen::tick);
        ModeGreyscale.registerShader(modBus);
    }

    private static void tick(Minecraft mc) {
        boolean canOpen = mc.player != null && mc.screen == null && mc.getOverlay() == null;
        if (isPending && canOpen && !RideClient.isActive() && !RideClient.isCovered()) mc.setScreen(new ModeScreen());
    }

    @Override
    protected void init() {
        int bandTop = ModeStage.getBandTop(height);
        int room = height - BAND_LIMIT - bandTop - 2 * BAND_PADDING;
        layOutColumns(bandTop);
        for (float scale : TEXT_SCALES) {
            textScale = scale;
            splitText();
            if (textHeight <= room) break;
        }
        textTop = bandTop + BAND_PADDING;
        bandEnd = textTop + textHeight + BAND_PADDING;
        stage.setLayout(TITLE_BOTTOM, bandTop - ART_GAP, bandEnd);
        addRenderableWidget(Button.builder(Component.translatable(LANG_KEY + "confirm"), b -> confirm())
                .bounds(width / 2 - 60, height - 26, 120, 20).build());
    }

    private void layOutColumns(int bandTop) {
        float push = ModeBolt.getMaxPush(width);
        int leftEnd = ModeBolt.getLeftmost(width, height, -push, bandTop, height) - BOLT_MARGIN;
        int rightStart = ModeBolt.getRightmost(width, height, push, bandTop, height) + BOLT_MARGIN;
        int rightEnd = width - SIDE_MARGIN;
        leftCentre = (SIDE_MARGIN + leftEnd) / 2;
        rightCentre = (rightStart + rightEnd) / 2;
        int room = Math.min(leftEnd - SIDE_MARGIN, rightEnd - rightStart);
        textWidth = Math.max(MIN_TEXT_WIDTH, Math.min(MAX_TEXT_WIDTH, room));
    }

    private void splitText() {
        textHeight = 0;
        for (HwMode mode : HwMode.values()) {
            List<List<FormattedCharSequence>> coloured = getParagraphs(mode, true);
            float linesHeight = -LINE_GAP;
            for (var paragraph : coloured) linesHeight += LINE_GAP + paragraph.size() * font.lineHeight * textScale;
            int total = font.lineHeight + NAME_GAP + Math.round(linesHeight);
            texts.put(mode, new ModeText(coloured, getParagraphs(mode, false), total));
            textHeight = Math.max(textHeight, total);
        }
    }

    private List<List<FormattedCharSequence>> getParagraphs(HwMode mode, boolean isColoured) {
        List<List<FormattedCharSequence>> all = new ArrayList<>();
        for (int i = 1; i <= PARAGRAPHS; i++) {
            String key = mode.translationKey() + ".line" + i;
            if (!I18n.exists(key)) continue;
            Component text = Component.translatable(key);
            if (!isColoured) text = Component.literal(ChatFormatting.stripFormatting(text.getString()));
            all.add(font.split(text, Math.round(textWidth / textScale)));
        }
        return all;
    }

    private HwMode getShownMode(int mouseX, int mouseY) {
        boolean canHover = movedSincePick && mouseX >= 0 && mouseX < width && mouseY >= 0 && mouseY < bandEnd;
        if (canHover) return Objects.requireNonNullElse(stage.getModeAt(mouseX, mouseY), selected);
        return selected;
    }

    private void pick(HwMode mode) {
        selected = mode;
        movedSincePick = false;
    }

    @Override
    public void mouseMoved(double mouseX, double mouseY) {
        movedSincePick = true;
        super.mouseMoved(mouseX, mouseY);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) return true;
        HwMode side = stage.getModeAt(mouseX, mouseY);
        if (side == null) return false;
        pick(side);
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        if (key != GLFW.GLFW_KEY_LEFT && key != GLFW.GLFW_KEY_RIGHT) return super.keyPressed(key, scanCode, modifiers);
        pick(key == GLFW.GLFW_KEY_LEFT ? HwMode.STANDARD : HwMode.PROGRESSION);
        return true;
    }

    private void confirm() {
        ClientPacketListener connection = minecraft.getConnection();
        if (connection != null && connection.hasChannel(ModeChoicePayload.TYPE)) {
            PacketDistributor.sendToServer(new ModeChoicePayload(selected.id()));
        }
        isPending = false;
        onClose();
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {}

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        HwMode shownMode = getShownMode(mouseX, mouseY);
        stage.draw(g, width, height, shownMode, (Util.getMillis() - openedAt) / 1000f, mouseX, mouseY);
        drawPlate(g, title, TITLE_TOP, TITLE_BOTTOM, TITLE_TOP + 4, WHITE);
        drawMode(g, HwMode.STANDARD, leftCentre, shownMode);
        drawMode(g, HwMode.PROGRESSION, rightCentre, shownMode);
        int noteTop = height - NOTE_TOP;
        drawPlate(g, Component.translatable(LANG_KEY + "note"), noteTop, noteTop + NOTE_HEIGHT, noteTop + 3, NOTE_COLOUR);
        super.render(g, mouseX, mouseY, partialTick);
    }

    private void drawMode(GuiGraphics g, HwMode mode, int x, HwMode shownMode) {
        boolean isShown = mode == shownMode;
        Component name = Component.translatable(mode.translationKey());
        if (mode == selected) name = name.copy().withStyle(ChatFormatting.YELLOW, ChatFormatting.UNDERLINE);
        else if (!isShown) name = name.copy().withStyle(ChatFormatting.GRAY);
        ModeText text = texts.get(mode);
        int nameY = textTop + (textHeight - text.height) / 2;
        g.drawCenteredString(font, name, x, nameY, WHITE);

        float y = nameY + font.lineHeight + NAME_GAP;
        for (List<FormattedCharSequence> paragraph : isShown ? text.coloured : text.plain) {
            for (FormattedCharSequence line : paragraph) {
                g.pose().pushPose();
                g.pose().translate(x, y, 0);
                g.pose().scale(textScale, textScale, 1);
                g.drawString(font, line, -font.width(line) / 2, 0, isShown ? TEXT_COLOUR : DIM_TEXT_COLOUR);
                g.pose().popPose();
                y += font.lineHeight * textScale;
            }
            y += LINE_GAP;
        }
    }

    private void drawPlate(GuiGraphics g, Component text, int top, int bottom, int textY, int textColour) {
        int halfWidth = font.width(text) / 2 + PLATE_PADDING;
        for (int i = 0; i < PLATE_STEPS; i++) {
            int x0 = width / 2 - halfWidth + i * PLATE_STEP;
            int x1 = width / 2 + halfWidth - i * PLATE_STEP;
            int y0 = top + i * PLATE_STEP;
            int y1 = bottom - i * PLATE_STEP;
            if (x1 - x0 < 3 * PLATE_STEP || y1 - y0 < 3 * PLATE_STEP) break;
            int colour = (i == 0 ? 0x50 : 0x48) << 24 | 0x05040A;
            g.fill(x0 + PLATE_STEP, y0, x1 - PLATE_STEP, y1, colour);
            g.fill(x0, y0 + PLATE_STEP, x0 + PLATE_STEP, y1 - PLATE_STEP, colour);
            g.fill(x1 - PLATE_STEP, y0 + PLATE_STEP, x1, y1 - PLATE_STEP, colour);
        }
        g.drawCenteredString(font, text, width / 2, textY, textColour);
    }
}
