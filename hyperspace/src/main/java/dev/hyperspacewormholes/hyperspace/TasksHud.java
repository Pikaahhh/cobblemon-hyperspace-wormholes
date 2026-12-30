package dev.hyperspacewormholes.hyperspace;

import com.cobblemon.mod.common.client.CobblemonClient;
import com.cobblemon.mod.common.client.gui.battle.BattleGUI;
import com.cobblemon.mod.common.pokemon.Pokemon;
import dev.hyperspacewormholes.wormholes.client.WormholesClient;
import java.util.*;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.*;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.client.*;
import net.minecraft.client.gui.*;
import net.minecraft.network.chat.*;

public class TasksHud {
    private static final int BOX_SIZE = 7;
    private static final int TEXT_X = BOX_SIZE + 4;
    private static final int LINE_HEIGHT = 11;
    private static final int TASK_HEIGHT = 20;
    private static final int SECTION_GAP = 4;
    private static final int LEFT = 4;
    private static final int TOP = 4;
    private static final int MARGIN = 4;
    private static final int HOTBAR_HEIGHT = 48;
    private static final int PARTY_SLOT_HEIGHT = 30;
    private static final int PARTY_RIGHT = 68;
    private static final int WHITE = 0xFFFFFFFF;
    private static final int GREY = 0xFFAAAAAA;
    private static final int DARK = 0xFF555555;
    private static final int GREEN = 0xFF55FF55;
    private static final float SCALE = 0.9f;
    private static final float MIN_SCALE = 0.5f;
    private static final String TITLE = "Current Hyperspace Tasks:";
    private static final String MISSION_TITLE = "Hyperspace Task:";
    private static final String ALL_DONE = "All Tasks Complete! A Golden Pokeball can now be found.";

    private static List<Tasks.Line> tasks = List.of();
    private static List<Tasks.Line> missions = List.of();

    private static int charsToHide;
    private static int drawnChars;
    private static int lastDrawnChars;

    private static int contentWidth;
    private static int contentHeight;
    private static int left;
    private static float scale = SCALE;
    private static long ticks;
    private static long lastHidden = -1000;

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(Tasks.TasksPacket.TYPE, (packet, context) -> {
            tasks = packet.tasks();
            missions = packet.missions();
        });
        WormholesClient.onDisconnect(() -> {
            tasks = List.of();
            missions = List.of();
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            ticks++;
            if (client.player != null && isHidden(client)) lastHidden = ticks;
        });
        HudRenderCallback.EVENT.register(TasksHud::render);
    }

    private static boolean isHidden(Minecraft mc) {
        return mc.options.hideGui || mc.getDebugOverlay().showDebugScreen() || CobblemonClient.INSTANCE.getBattle() != null
                || mc.screen instanceof BattleGUI;
    }

    private static void render(GuiGraphics graphics, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (HoopaGlitch.isTaskListHidden()) {
            drawGlitch(graphics);
            return;
        }
        if (tasks.isEmpty() && missions.isEmpty() || !HyperspaceMusic.isInside() || isHidden(mc) || ticks - lastHidden <= 20) return;

        boolean allDone = !tasks.isEmpty() && tasks.stream().allMatch(Tasks.Line::isDone);
        measureContent(mc.font, allDone);
        updateLayout(graphics.guiWidth(), graphics.guiHeight());
        charsToHide = HoopaGlitch.getGlitchedChars(lastDrawnChars, 3);
        drawnChars = 0;

        graphics.pose().pushPose();
        graphics.pose().translate(left, TOP, 0);
        graphics.pose().scale(scale, scale, 1f);
        int y = 0;
        if (!tasks.isEmpty()) y = drawSection(graphics, mc.font, TITLE, tasks, allDone, y);
        if (allDone) {
            graphics.drawString(mc.font, createText(ALL_DONE).withStyle(ChatFormatting.YELLOW), 0, y, WHITE, true);
            y += LINE_HEIGHT;
        }
        if (!missions.isEmpty()) drawSection(graphics, mc.font, MISSION_TITLE, missions, false, tasks.isEmpty() ? y : y + SECTION_GAP);
        graphics.pose().popPose();
        drawGlitch(graphics);
        lastDrawnChars = drawnChars;
    }

    private static int drawSection(GuiGraphics graphics, Font font, String title, List<Tasks.Line> lines, boolean allDone, int y) {
        graphics.drawString(font, createText(title).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), 0, y, WHITE, true);
        y += LINE_HEIGHT;
        for (Tasks.Line line : lines) {
            boolean faded = allDone || line.isDone();
            int textColour = faded ? DARK : WHITE;
            int rewardColour = faded ? DARK : GREY;
            graphics.renderOutline(0, y, BOX_SIZE, BOX_SIZE, textColour);
            if (line.isDone()) graphics.drawString(font, "✔", 0, y - 1, GREEN, true);
            MutableComponent text = createText(getText(line)).withStyle(style -> style.withStrikethrough(line.isDone()));
            graphics.drawString(font, text, TEXT_X, y, textColour, !faded);
            MutableComponent reward = createText(getRewardText(line)).withStyle(style -> style.withStrikethrough(line.isDone()));
            graphics.drawString(font, reward, TEXT_X, y + LINE_HEIGHT - 1, rewardColour, !faded);
            y += TASK_HEIGHT;
        }
        return y;
    }

    private static void measureContent(Font font, boolean allDone) {
        contentHeight = TASK_HEIGHT * (tasks.size() + missions.size()) + (allDone ? LINE_HEIGHT : 0);
        contentWidth = allDone ? font.width(ALL_DONE) : 0;
        if (!tasks.isEmpty()) measureTitle(font, TITLE);
        if (!missions.isEmpty()) measureTitle(font, MISSION_TITLE);
        if (!tasks.isEmpty() && !missions.isEmpty()) contentHeight += SECTION_GAP;
        Stream.concat(tasks.stream(), missions.stream()).flatMap(line -> Stream.of(getText(line), getRewardText(line)))
                .forEach(text -> contentWidth = Math.max(contentWidth, TEXT_X + font.width(text)));
    }

    private static void measureTitle(Font font, String title) {
        contentHeight += LINE_HEIGHT;
        contentWidth = Math.max(contentWidth, font.width(Component.literal(title).withStyle(ChatFormatting.BOLD)));
    }

    private static void updateLayout(int width, int height) {
        int right = width / 2 - MARGIN;
        int besideX = PARTY_RIGHT + MARGIN;
        List<Pokemon> party = CobblemonClient.INSTANCE.getStorage().getParty().getSlots();
        boolean hasParty = party.stream().anyMatch(Objects::nonNull);
        int bottom = height - HOTBAR_HEIGHT;
        if (hasParty) bottom = height / 2 - party.size() * PARTY_SLOT_HEIGHT / 2 - 10 - MARGIN;

        float corner = getScale(bottom - TOP, right - LEFT);
        float beside = getScale(height - HOTBAR_HEIGHT - TOP, right - besideX);
        boolean inCorner = !hasParty || corner >= MIN_SCALE && (corner >= SCALE || corner >= beside);
        left = inCorner ? LEFT : besideX;
        scale = Math.max(inCorner ? corner : beside, MIN_SCALE);
    }

    private static float getScale(int maxHeight, int maxWidth) {
        float heightScale = Math.max(0, maxHeight) / (float) contentHeight;
        float widthScale = Math.max(0, maxWidth) / (float) contentWidth;
        return Math.min(SCALE, Math.min(heightScale, widthScale));
    }

    private static void drawGlitch(GuiGraphics graphics) {
        graphics.pose().pushPose();
        graphics.pose().translate(left, TOP, 0);
        graphics.pose().scale(scale, scale, 1f);
        HoopaGlitch.draw(graphics, contentWidth, contentHeight);
        graphics.pose().popPose();
    }

    private static MutableComponent createText(String text) {
        int hidden = Math.min(charsToHide, text.length());
        charsToHide -= hidden;
        drawnChars += text.length();
        return HoopaEvent.scrambleText(text, hidden);
    }

    private static String getText(Tasks.Line line) {
        if (line.goal() <= 1) return line.text();
        return line.text() + " " + line.progress() + "/" + line.goal();
    }

    private static String getRewardText(Tasks.Line line) {
        return "Reward: " + line.reward();
    }
}
