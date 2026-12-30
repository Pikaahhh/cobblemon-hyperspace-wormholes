package dev.hyperspacewormholes.wormholes.client.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import dev.hyperspacewormholes.wormholes.modes.HwMode;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.opengl.GL11;

public final class ModeStage {
    static final float LOOP_SECONDS = 12f;
    private static final float FOLLOW_SPEED = 6;
    private static final float MAX_FRAME_SECONDS = 0.15f;

    final StageQuads quads = new StageQuads();
    final ModeBolt bolt = new ModeBolt();
    final ModeSide standard = new ModeSide(this, true);
    final ModeSide progression = new ModeSide(this, false);
    int width;
    int height;
    int artTop;
    int artBottom;
    int bandEnd;
    float frameTicks;
    float lookX;
    float lookY;
    private final ModeHeroes heroes = new ModeHeroes(this);
    private long lastNanos;

    public void setLayout(int artTop, int artBottom, int bandEnd) {
        this.artTop = artTop;
        this.artBottom = artBottom;
        this.bandEnd = bandEnd;
    }

    public static int getBandTop(int height) {
        return Math.round(height * 2 / 3f);
    }

    public @Nullable HwMode getModeAt(double mouseX, double mouseY) {
        if (mouseX < 0 || mouseX >= width || mouseY < 0 || mouseY >= height) return null;
        if (mouseX < bolt.getMiddle((int) mouseY)) return HwMode.STANDARD;
        return HwMode.PROGRESSION;
    }

    public void draw(GuiGraphics g, int width, int height, HwMode picked, float time, int mouseX, int mouseY) {
        this.width = width;
        this.height = height;
        update(picked, mouseX, mouseY);

        g.flush();
        g.enableScissor(0, 0, width, height);
        clearDepth();
        RenderSystem.disableCull();
        quads.pose = g.pose().last().pose();
        standard.drawBackground(time);
        progression.drawBackground(time);
        standard.drawMotes(time);
        progression.drawMotes(time);
        heroes.draw(g, time);

        RenderSystem.disableDepthTest();
        drawStreaksAndSpecks(time);
        standard.drawBand();
        progression.drawBand();
        ModeGreyscale.draw(standard, progression);
        standard.drawShade();
        progression.drawShade();
        bolt.draw(quads, time);
        RenderSystem.enableDepthTest();
        RenderSystem.enableCull();
        g.disableScissor();
        clearDepth();
    }

    private void update(HwMode picked, int mouseX, int mouseY) {
        long now = System.nanoTime();
        float seconds = 0;
        float follow = 1;
        if (lastNanos != 0) {
            seconds = Mth.clamp((now - lastNanos) / 1.0e9f, 0, MAX_FRAME_SECONDS);
            follow = Math.min(1, seconds * FOLLOW_SPEED);
        }
        lastNanos = now;
        frameTicks = seconds * 20;

        boolean isStandard = picked == HwMode.STANDARD;
        standard.updateGrey(isStandard, follow);
        progression.updateGrey(!isStandard, follow);
        bolt.update(width, height, isStandard, follow);
        float halfWidth = width / 2f;
        float halfHeight = height / 2f;
        lookX += (Mth.clamp((mouseX - halfWidth) / halfWidth, -1, 1) - lookX) * follow;
        lookY += (Mth.clamp((mouseY - halfHeight) / halfHeight, -1, 1) - lookY) * follow;
    }

    private void drawStreaksAndSpecks(float time) {
        BufferBuilder streaks = StageQuads.beginFills(true);
        standard.addStreaks(streaks, time);
        progression.addStreaks(streaks, time);
        StageQuads.endFills(streaks);

        BufferBuilder specks = StageQuads.beginFills(true);
        standard.addSpecks(specks, time);
        progression.addSpecks(specks, time);
        StageQuads.endFills(specks);
    }

    static void clearDepth() {
        RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
    }

    // Always a whole number of cycles, or it jumps when the loop starts again
    static float getWave(float time, int cycles, float phase) {
        return Mth.sin(time * Mth.TWO_PI * cycles / LOOP_SECONDS + phase);
    }
}
