package dev.hyperspacewormholes.hyperspace;

import com.cobblemon.mod.common.client.CobblemonClient;
import com.cobblemon.mod.common.client.gui.battle.BattleGUI;
import com.cobblemon.mod.common.pokemon.Pokemon;
import dev.hyperspacewormholes.Packets;
import net.minecraft.ChatFormatting;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.common.NeoForge;

import java.util.List;
import java.util.Objects;

/** Draws the trip's task list on the HUD. */
public class TasksHud {
    private static final int BOX = 7;
    private static final int INDENT = BOX + 4;
    private static final int LINE = 11;
    private static final int GAP = 4;
    private static final int ENTRY = 20;
    private static final float SCALE = 0.9f, SMALLEST_SCALE = 0.5f;
    private static final int LEFT = 4, TOP = 4, CLEAR = 4;
    private static final int PARTY_SLOT = 30, PARTY_RIGHT = 68;
    private static final int BOTTOM_KEEP = 48;
    private static final int LINGER = 20;
    private static final int WHITE = 0xFFFFFFFF;
    private static final int GREY = 0xFFAAAAAA;
    private static final int DARK = 0xFF555555;
    private static final int GREEN = 0xFF55FF55;
    private static final int GLITCH_STEP = 3;
    private static final String TITLE = "Current Hyperspace Tasks:";
    private static final String ALL_DONE = "All Tasks Complete! A Golden Pokeball can now be found.";
    private static final String MISSION_TITLE = "Hyperspace Task:";

    private static List<Tasks.Line> tasks = List.of();
    private static List<Tasks.Line> missions = List.of();
    private static int eaten, drawnChars, lastDrawnChars, widest, tall;
    private static float shown = SCALE;
    private static int atX, atY;
    private static long ticks, lastHidden = -1000;

    public static void register() {
        Packets.onClient(Tasks.Sync.TYPE, payload -> {
            tasks = payload.tasks();
            missions = payload.missions();
        });
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> {
            tasks = List.of();
            missions = List.of();
        });
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> {
            Minecraft mc = Minecraft.getInstance();
            ticks++;
            if (mc.player != null && hiddenNow(mc)) lastHidden = ticks;
        });
        NeoForge.EVENT_BUS.addListener((RenderGuiEvent.Post event) -> render(event.getGuiGraphics(), event.getPartialTick()));
    }

    private static boolean hiddenNow(Minecraft mc) {
        return mc.options.hideGui || mc.getDebugOverlay().showDebugScreen() || CobblemonClient.INSTANCE.getBattle() != null
                || mc.screen instanceof BattleGUI;
    }

    private static void render(GuiGraphics graphics, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (HoopaGlitch.hidden()) {
            glitch(graphics, shown);
            return;
        }
        if (tasks.isEmpty() && missions.isEmpty() || hiddenNow(mc) || ticks - lastHidden <= LINGER) return;
        Font font = mc.font;
        boolean all = !tasks.isEmpty() && tasks.stream().allMatch(Tasks.Line::done);
        measure(font, all);
        place(graphics.guiWidth(), graphics.guiHeight());
        eaten = HoopaGlitch.eaten(lastDrawnChars, GLITCH_STEP);
        drawnChars = 0;
        graphics.pose().pushPose();
        graphics.pose().translate(atX, atY, 0);
        graphics.pose().scale(shown, shown, 1f);
        int y = 0;
        if (!tasks.isEmpty()) {
            title(graphics, font, chars(TITLE).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), y);
            y += LINE;
            for (Tasks.Line line : tasks) {
                line(graphics, font, line, y, all || line.done());
                y += ENTRY;
            }
            if (all) {
                title(graphics, font, chars(ALL_DONE).withStyle(ChatFormatting.YELLOW), y);
                y += LINE;
            }
        }
        if (!missions.isEmpty()) {
            if (!tasks.isEmpty()) y += GAP;
            title(graphics, font, chars(MISSION_TITLE).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), y);
            y += LINE;
            for (Tasks.Line line : missions) {
                line(graphics, font, line, y, line.done());
                y += ENTRY;
            }
        }
        graphics.pose().popPose();
        glitch(graphics, shown);
        lastDrawnChars = drawnChars;
    }

    private static void measure(Font font, boolean all) {
        widest = 0;
        tall = 0;
        if (!tasks.isEmpty()) {
            widest = Math.max(widest, font.width(Component.literal(TITLE).withStyle(ChatFormatting.BOLD)));
            tall += LINE;
            for (Tasks.Line line : tasks) {
                widest = Math.max(widest, entryWidth(font, line));
                tall += ENTRY;
            }
            if (all) {
                widest = Math.max(widest, font.width(ALL_DONE));
                tall += LINE;
            }
        }
        if (!missions.isEmpty()) {
            if (!tasks.isEmpty()) tall += GAP;
            widest = Math.max(widest, font.width(Component.literal(MISSION_TITLE).withStyle(ChatFormatting.BOLD)));
            tall += LINE;
            for (Tasks.Line line : missions) {
                widest = Math.max(widest, entryWidth(font, line));
                tall += ENTRY;
            }
        }
    }

    private static void place(int width, int height) {
        if (widest <= 0 || tall <= 0) return;
        int right = width / 2 - CLEAR;
        List<Pokemon> party = CobblemonClient.INSTANCE.getStorage().getParty().getSlots();
        boolean drawn = party.stream().anyMatch(Objects::nonNull);
        int partyTop = drawn ? height / 2 - party.size() * PARTY_SLOT / 2 - 10 - CLEAR : height - BOTTOM_KEEP;
        float corner = fit(partyTop - TOP, right - LEFT);
        int besideX = PARTY_RIGHT + CLEAR;
        float beside = fit(height - BOTTOM_KEEP - TOP, right - besideX);
        if (!drawn || corner >= SMALLEST_SCALE && (corner >= SCALE || corner >= beside)) {
            set(LEFT, TOP, Math.max(corner, SMALLEST_SCALE));
        } else {
            set(besideX, TOP, Math.max(beside, SMALLEST_SCALE));
        }
    }

    private static float fit(int room, int width) {
        return Math.min(SCALE, Math.min(Math.max(0, room) / (float) tall, Math.max(0, width) / (float) widest));
    }

    private static void set(int x, int y, float scale) {
        atX = x;
        atY = y;
        shown = scale;
    }

    private static void glitch(GuiGraphics graphics, float scale) {
        graphics.pose().pushPose();
        graphics.pose().translate(atX, atY, 0);
        graphics.pose().scale(scale, scale, 1f);
        HoopaGlitch.draw(graphics, 0, 0, widest, tall);
        graphics.pose().popPose();
    }

    private static MutableComponent chars(String text) {
        int gone = Math.min(eaten, text.length());
        eaten -= gone;
        drawnChars += text.length();
        return HoopaEvent.scrambled(text, gone);
    }

    private static String text(Tasks.Line line) {
        return line.text() + (line.goal() > 1 ? " " + line.progress() + "/" + line.goal() : "");
    }

    private static String reward(Tasks.Line line) {
        return "Reward: " + line.reward();
    }

    private static int entryWidth(Font font, Tasks.Line line) {
        return INDENT + Math.max(font.width(text(line)), font.width(reward(line)));
    }

    private static void title(GuiGraphics graphics, Font font, MutableComponent text, int y) {
        graphics.drawString(font, text, 0, y, WHITE, true);
    }

    private static void line(GuiGraphics graphics, Font font, Tasks.Line line, int y, boolean faded) {
        graphics.renderOutline(0, y, BOX, BOX, faded ? DARK : WHITE);
        if (line.done()) graphics.drawString(font, "✔", 0, y - 1, GREEN, true);
        MutableComponent text = chars(text(line));
        text.withStyle(style -> style.withStrikethrough(line.done()));
        graphics.drawString(font, text, INDENT, y, faded ? DARK : WHITE, !faded);
        MutableComponent reward = chars(reward(line));
        reward.withStyle(style -> style.withStrikethrough(line.done()));
        graphics.drawString(font, reward, INDENT, y + LINE - 1, faded ? DARK : GREY, !faded);
    }
}
