package dev.hyperspacewormholes.wormholes.client.render;

import com.cobblemon.mod.common.api.pokemon.PokemonSpecies;
import com.cobblemon.mod.common.client.gui.PokemonGuiUtilsKt;
import com.cobblemon.mod.common.client.gui.ProfileTransformType;
import com.cobblemon.mod.common.client.render.models.blockbench.FloatingState;
import com.cobblemon.mod.common.entity.PoseType;
import com.cobblemon.mod.common.pokemon.Species;
import com.cobblemon.mod.common.util.math.QuaternionUtilsKt;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.hyperspacewormholes.wormholes.Wormholes;
import dev.hyperspacewormholes.wormholes.modes.HwMode;
import dev.hyperspacewormholes.wormholes.ride.WormholeType;
import dev.hyperspacewormholes.wormholes.zmove.BurnsSkyTimeline;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * The mode screen's picture (ModeScreen), covering the whole screen: Standard on the left (Latios and Latias flying out
 * of a wormhole in the Ultra Warp Ride tunnel) and Progression on the right (Ultra Necrozma mid Z-Move in Ultra
 * Megalopolis gold), split by a pixel lightning bolt. Every motion loops every LOOP seconds. Each half has a dark band
 * at the bottom for ModeScreen's text, and the half not shown is greyed (mode_grey shader) and dimmed. Each Pokemon has
 * a SHINY_CHANCE to be shiny, rolled when the screen opens.
 */
public final class ModeStage {
    public static final float LOOP = 12f;
    private static final float TAU = Mth.TWO_PI;
    private static final float PUSH = 0.03f, DIM = 0.5f, LOW_ANGLE = -6f;
    /** The bolt's three strokes, as fractions down the picture and offsets across it. */
    private static final float[][] BOLT = {{0, 0.045f}, {0.32f, -0.045f}, {0.68f, 0.045f}, {1, -0.045f}};
    private static final Set<String> ULTRA_NECROZMA = Set.of("ultra-fusion");
    private static final float[] SPACE_SMOKE = {0.143f, 0.143f, 0.43f}, SPACE_CLOUD = {0.09f, 0.13f, 0.44f};
    private static final float[] CITY_SMOKE = {0.22f, 0.16f, 0.07f}, CITY_CLOUD = {0.24f, 0.17f, 0.05f};
    private static final float[] SPACE_MIDDLE = {0.008f, 0.008f, 0.026f}, CITY_MIDDLE = {0.024f, 0.016f, 0.016f};
    private static final float[] BLUE = {0.55f, 0.78f, 1f}, GOLD = {1f, 0.8f, 0.34f};
    private static final float[] COOL = {0.9f, 0.96f, 1f}, WARM = {1f, 0.95f, 0.86f};
    private static final int MOTES = 14, SPECKS = 9, STREAKS = 22, BLOCK_LIGHT = 15, MARGIN = 3, BOLT_WIDTH = 3;
    /** Each Pokemon's chance to be shiny, rolled once each time the screen opens. */
    private static final float SHINY_CHANCE = 0.2f;
    private static final ResourceLocation BALL_CUBE = Wormholes.id("textures/effect/burns_sky/ball_cube.png");
    private static final ResourceLocation BALL_GLOW = Wormholes.id("textures/effect/burns_sky/glow.png");
    /** The ball's cubes as Light That Burns the Sky draws them (BurnsSkyEffects): half sizes, light, spins per loop. */
    private static final float[] BALL_SHELLS = {0.42f, 0.62f, 0.8f, 0.95f, 1.08f}, BALL_LIGHT = {1f, 0.9f, 0.55f, 0.3f, 0.12f};
    private static final int[] BALL_SPINS = {1, -2, 1, -1, -1};
    private static final float[] BALL_LIME = {120 / 255f, 1f, 0}, BALL_CHARTREUSE = {189 / 255f, 1f, 0};
    private static final float MASK_Z = 1000, WORMHOLE_Z = -300, BAND_ALPHA = 0.82f;
    /** How much further down the wormhole sits than halfway between Latias's and Latios's centres, in art-area heights. */
    private static final float WORMHOLE_LOWER = 0.09f;
    private static final int BAND_STEPS = 3;
    /** Ultra Necrozma's view yaw: facing the viewer, then turned 15 degrees towards the bolt. */
    private static final float NECROZMA_YAW = -36.6f + 15;
    /** How far below the bands Ultra Necrozma's feet reach, so they are off screen. */
    private static final float FEET_BELOW = 6;
    /** How far down the band (from its top to its end) the Latios and Latias pair reach behind it. */
    private static final float PAIR_BELOW = 0.45f;
    /** The proportions of the box the pair are laid out in (it is then scaled to fit, ModeStage.standard). */
    private static final float PAIR_GROWTH = 1.18f;
    /** Light That Burns the Sky's mouth: the jaw's pivot and this many times on from the head's (BurnsSkyClient). */
    private static final float MOUTH_TIP = 1.8f;
    /** The bolt's glow each side of it: the light of each GLOW_STEP-pixel layer stepping out. */
    private static final float[] GLOW = {0.5f, 0.28f, 0.12f};
    private static final int GLOW_STEP = 2;
    private static final float BALL_TILT = 0.35f;
    private static @Nullable ShaderInstance greyShader;
    private static @Nullable TextureTarget copy;

    private final Map<String, FloatingState> states = new HashMap<>();
    private long lastNanos;
    private float frameTicks, push, dimLeft, dimRight, greyLeft, greyRight, lookX, lookY;
    private int px, py, pw, ph, artTop = -1, artBottom = -1, bandEndLeft = -1, bandEndRight = -1;
    private Matrix4f frameMatrix = new Matrix4f();
    private boolean coverLeft;
    private final Set<String> logged = new java.util.HashSet<>();
    private int[] seam = new int[0];
    /** Where the ball of light goes this frame {x, y, radius}, worked out while Ultra Necrozma is framed; null if not. */
    private float @Nullable [] ballDraw;

    public void draw(GuiGraphics g, int x, int y, int w, int h, HwMode selected, float t, int mouseX, int mouseY) {
        long now = System.nanoTime();
        float dt = lastNanos == 0 ? 0 : Mth.clamp((now - lastNanos) / 1.0e9f, 0, 0.15f);
        frameTicks = dt * 20;
        lastNanos = now;
        float follow = seam.length == 0 ? 1 : Math.min(1, dt * 6);
        push += ((selected == HwMode.STANDARD ? 1 : -1) * w * PUSH - push) * follow;
        dimLeft += ((selected == HwMode.STANDARD ? 0 : DIM) - dimLeft) * follow;
        dimRight += ((selected == HwMode.PROGRESSION ? 0 : DIM) - dimRight) * follow;
        greyLeft += ((selected == HwMode.STANDARD ? 0 : 1) - greyLeft) * follow;
        greyRight += ((selected == HwMode.PROGRESSION ? 0 : 1) - greyRight) * follow;
        lookX += (Mth.clamp((mouseX - (x + w / 2f)) / (w / 2f), -1, 1) - lookX) * follow;
        lookY += (Mth.clamp((mouseY - (y + h / 2f)) / (h / 2f), -1, 1) - lookY) * follow;
        layout(x, y, w, h);
        WarpTextures.ensureReady();
        UltraTunnelTextures.ensureReady();

        g.flush();
        g.enableScissor(x, y, x + w, y + h);
        RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
        RenderSystem.disableCull();
        Matrix4f m = g.pose().last().pose();
        background(m, true, t, SPACE_MIDDLE, SPACE_SMOKE, SPACE_CLOUD, 0.5f);
        background(m, false, t, CITY_MIDDLE, CITY_SMOKE, CITY_CLOUD, 0.35f);
        motes(m, true, t);
        motes(m, false, t);

        frameMatrix = m;
        coverLeft = false;
        mask(m, false);
        standard(g, t);
        g.flush();
        RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
        coverLeft = true;
        mask(m, true);
        progression(g, t);
        g.flush();
        RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);

        RenderSystem.disableDepthTest();
        streaks(m, t);
        specks(m, t);
        band(m, true);
        band(m, false);
        greyscale(m);
        shade(m, true, dimLeft);
        shade(m, false, dimRight);
        bolt(m, t);
        RenderSystem.enableDepthTest();
        RenderSystem.enableCull();
        g.disableScissor();
        RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
    }

    /** Registers the greyscale shader (shaders/core/mode_grey). */
    public static void registerShader(IEventBus modBus) {
        modBus.addListener((RegisterShadersEvent event) -> {
            try {
                event.registerShader(new ShaderInstance(event.getResourceProvider(), Wormholes.id("mode_grey"),
                        DefaultVertexFormat.POSITION_TEX_COLOR), shader -> greyShader = shader);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });
    }

    /** Where each half's dark band ends (just under its text); the bottom of the picture until this is called. */
    public void bandEnds(int left, int right) {
        bandEndLeft = left;
        bandEndRight = right;
    }

    /** Where the dark band under each half starts: the bottom third of a picture at y, h high. */
    public static int bandTop(int y, int h) {
        return y + Math.round(h * 2 / 3f);
    }

    /**
     * The band of the picture the Pokemon keep to (ModeScreen puts its text below it); the whole height until this is
     * called.
     */
    public void frame(int top, int bottom) {
        artTop = top;
        artBottom = bottom;
    }

    /** Which half the point is over, by the bolt as last drawn; null outside the picture. */
    public @Nullable HwMode sideAt(double mx, double my) {
        if (seam.length == 0 || mx < px || mx >= px + pw || my < py || my >= py + ph) return null;
        int row = Mth.clamp((int) (my - py), 0, ph - 1);
        return mx < seam[row] ? HwMode.STANDARD : HwMode.PROGRESSION;
    }

    private void layout(int x, int y, int w, int h) {
        px = x;
        py = y;
        pw = w;
        ph = h;
        if (seam.length != h) seam = new int[h];
        for (int row = 0; row < h; row++) seam[row] = boltX(x, w, h, row, push);
    }

    /** The bolt's x on a row of a picture at x, w wide and h high, pushed push across. */
    public static int boltX(int x, int w, int h, int row, float push) {
        float f = (row + 0.5f) / h;
        int k = 1;
        while (k < BOLT.length - 1 && f > BOLT[k][0]) k++;
        float a = Mth.clamp((f - BOLT[k - 1][0]) / (BOLT[k][0] - BOLT[k - 1][0]), 0, 1);
        return Math.round(x + w / 2f + push + Mth.lerp(a, BOLT[k - 1][1], BOLT[k][1]) * Math.min(h, w * 0.6f));
    }

    /** How far the bolt moves towards the half that isn't picked, on a picture w wide. */
    public static float pushReach(int w) {
        return w * PUSH;
    }

    private static float wave(float t, int cycles, float phase) {
        return Mth.sin(t * TAU * cycles / LOOP + phase);
    }

    private static float frac(float v) {
        return v - Mth.floor(v);
    }

    private static float hash(int a, int b) {
        int n = a * 73856093 ^ b * 19349663;
        n = (n ^ (n >>> 13)) * 0x5bd1e995;
        n ^= n >>> 15;
        return (n & 0xFFFFFF) / (float) 0x1000000;
    }

    private float top() {
        return artTop < 0 ? py : Math.max(py, artTop);
    }

    private float bottom() {
        return artBottom < 0 ? py + ph : Math.min(py + ph, Math.max(artBottom, top() + 20));
    }

    /** The box a legend is fitted into: 45% of the picture's width by 60% of its height, within the art area. */
    private float heroWidth() {
        return pw * 0.45f;
    }

    private float heroHeight() {
        return Math.min(ph * 0.6f, bottom() - top() - 10);
    }

    /**
     * Latios and Latias, laid out together with Latias up and behind, then scaled and centred in their half under the
     * title, their tails PAIR_BELOW down behind the band, with the wormhole at the back.
     */
    private void standard(GuiGraphics g, float t) {
        float shiftX = -lookX * 4, shiftY = -lookY * 3;
        float top = top(), bottom = bottom();
        float boxW = heroWidth() * PAIR_GROWTH, boxH = ph * 0.6f * PAIR_GROWTH;
        float left, up;
        float[] union = pairUnion(boxW, boxH);
        if (union != null) {
            int bandTop = bandTop(py, ph);
            float ceiling = top + 3, floor = bandTop + (bandEnd() - bandTop) * PAIR_BELOW;
            int bolt = px + pw;
            for (int row = Math.max(0, Math.round(ceiling) - py); row < Math.min(ph, Math.round(floor) - py); row++) {
                bolt = Math.min(bolt, boltX(px, pw, ph, row, 0));
            }
            float fit = Math.min((floor - ceiling) / (union[3] - union[1]), (bolt - px - 8) / (union[2] - union[0]));
            boxW *= fit;
            boxH *= fit;
            left = (px + bolt) / 2f - fit * (union[0] + union[2]) / 2f;
            up = floor - fit * union[3];
        } else {
            boxW = Math.min(boxW, pw / 2f - 10);
            boxH = Math.min(boxH, bottom - top - 6);
            left = px + pw * 0.25f - boxW / 2f;
            up = (top + bottom) / 2f - boxH / 2f;
        }
        wormhole(g, t, left, up, boxW, boxH, Math.min(heroHeight() * 0.24f, heroWidth() * 0.16f), shiftX, shiftY);
        float breath = 1 + 0.012f * wave(t, 2, 0);
        freshDepth(g);
        model(g, t, "latias", "latias", Set.of(), PoseType.FLY, left + boxW * LATIAS_AT[0] + shiftX * 0.8f,
                up + boxH * LATIAS_AT[1] + shiftY * 0.8f + ph * 0.008f * wave(t, 2, 1.3f), boxW * LATIAS_AT[2] * breath,
                boxH * LATIAS_AT[3] * breath, 0, 312 + 2.5f * wave(t, 1, 0.8f), COOL);
        breath = 1 + 0.012f * wave(t, 2, 0.9f);
        freshDepth(g);
        model(g, t, "latios", "latios", Set.of(), PoseType.FLY, left + boxW * LATIOS_AT[0] + shiftX,
                up + boxH * LATIOS_AT[1] + shiftY + ph * 0.008f * wave(t, 2, 2.2f), boxW * LATIOS_AT[2] * breath,
                boxH * LATIOS_AT[3] * breath, 70, 316 + 2.5f * wave(t, 1, 0), COOL);
    }

    /** Where in the pair's box each is fitted: centre across and down, then the width and height of its own box. */
    private static final float[] LATIAS_AT = {0.38f, 0.33f, 0.6f, 0.6f}, LATIOS_AT = {0.64f, 0.67f, 0.64f, 0.6f};

    /** The pair's outline together in a boxW by boxH box at 0, 0 {left, top, right, bottom}, by their measured boxes. */
    private float @Nullable [] pairUnion(float boxW, float boxH) {
        float[] a = fitted("latias", LATIAS_AT, boxW, boxH), b = fitted("latios", LATIOS_AT, boxW, boxH);
        if (a == null || b == null) return null;
        return new float[] {Math.min(a[0], b[0]), Math.min(a[1], b[1]), Math.max(a[2], b[2]), Math.max(a[3], b[3])};
    }

    /** Where model would draw key's measured outline fitted into its part of a boxW by boxH box at 0, 0. */
    private float @Nullable [] fitted(String key, float[] at, float boxW, float boxH) {
        FloatingState state = states.get(key);
        float[] b = state == null ? null : ModePoses.bounds(state);
        if (b == null) return null;
        float w = b[2] - b[0], h = b[3] - b[1];
        float k = Math.min(boxW * at[2] / (20 * w), boxH * at[3] / (20 * h));
        float cx = boxW * at[0], cy = boxH * at[1];
        return new float[] {cx - k * 10 * w, cy - k * 10 * h, cx + k * 10 * w, cy + k * 10 * h};
    }

    /** The lower of the two bands' ends (the bottom of the picture until ModeScreen sets them). */
    private float bandEnd() {
        int end = Math.max(bandEndLeft, bandEndRight);
        return end < 0 ? py + ph : end;
    }

    /** Clears depth (keeping the mask over the other half) so each Pokemon only keeps depth against itself. */
    private void freshDepth(GuiGraphics g) {
        g.flush();
        Minecraft.getInstance().renderBuffers().bufferSource().endBatch();
        RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
        mask(frameMatrix, coverLeft);
    }

    /** The wormhole behind the pair, drawn first with depth cleared after it so the pair are drawn over it. */
    private void wormhole(GuiGraphics g, float t, float left, float up, float boxW, float boxH, float radius, float shiftX,
                          float shiftY) {
        float cx = Math.max(px + radius * 1.1f, left + boxW * 0.12f) + shiftX * 0.6f, cy = up + boxH * (LATIAS_AT[1] + LATIOS_AT[1]) / 2
                + (bottom() - top()) * WORMHOLE_LOWER + shiftY * 0.6f;
        Quaternionf facing = new Quaternionf().rotateY(30 * Mth.DEG_TO_RAD).rotateX(-6 * Mth.DEG_TO_RAD);
        PoseStack pose = g.pose();
        pose.pushPose();
        pose.translate(cx, cy, WORMHOLE_Z);
        pose.scale(radius, -radius, radius);
        WormholeVisual.draw(g.bufferSource(), pose.last().pose(), facing, new Quaternionf(), t * 20, 1f, 0, WormholeType.WATER, false, 1f);
        g.flush();
        WormholeVisual.rings(g.bufferSource(), pose.last().pose(), facing, 1f, 3, 0.82f + 0.18f * wave(t, 3, 0));
        g.flush();
        pose.popPose();
    }

    /**
     * Ultra Necrozma mid Z-Move, its feet FEET_BELOW under the bands and as large as lets the ball of light it holds
     * overhead show whole under the title.
     */
    private void progression(GuiGraphics g, float t) {
        float shiftX = -lookX * 4, shiftY = -lookY * 3;
        float top = top(), artH = bottom() - top;
        float half = pw / 2f, centre = px + pw * 0.75f + 4 + shiftX;
        float feet = bandEnd() + FEET_BELOW + shiftY + ph * 0.006f * wave(t, 2, 2.1f);
        ballDraw = null;
        freshDepth(g);
        model(g, t, "ultra_necrozma", "necrozma", ULTRA_NECROZMA, PoseType.PROFILE, centre, feet, half, artH, 80,
                NECROZMA_YAW + 2.5f * wave(t, 1, 1.6f), WARM, bounds -> {
                    float[] ball = ballAt(bounds);
                    float w = bounds[2] - bounds[0], h = bounds[3] - bounds[1];
                    float ext = ball == null ? 0 : ball[2] * BALL_SHELLS[4] * 1.3f;
                    float highest = ball == null ? bounds[1] : Math.min(bounds[1], ball[1] - ext);
                    float k = ball == null ? artH * 1.3f / (20 * h) : (feet - (top + 6)) / (20 * (bounds[3] - highest));
                    float ox = centre - k * 10 * (bounds[0] + bounds[2]), oy = feet - k * 20 * bounds[3];
                    if (ball != null) {
                        float bx = ox + k * 20 * ball[0], by = oy + k * 20 * ball[1], br = k * 20 * ball[2], reach = k * 20 * ext;
                        int bolt = px;
                        for (int row = Math.max(0, Math.round(by - reach) - py); row < Math.min(ph, Math.round(by + reach) - py); row++) {
                            bolt = Math.max(bolt, boltX(px, pw, ph, row, -pushReach(pw)));
                        }
                        float shove = Math.max(0, bolt + MARGIN + 2 - (bx - reach));
                        if (shove == 0) shove = Math.min(0, px + pw - 2 - (bx + reach));
                        ox += shove;
                        ballDraw = new float[] {bx + shove, by, br};
                    }
                    return new float[] {k, ox, oy};
                });
        float[] at = ballDraw;
        if (at == null) return;
        if (logged.add("ball")) {
            Wormholes.LOGGER.debug("Mode screen: light ball at {},{} radius {} px ({} blocks, at {} s of Light That Burns the Sky)",
                    Math.round(at[0]), Math.round(at[1]), Math.round(at[2]),
                    BurnsSkyTimeline.ballRadius(ModePoses.NECROZMA_MOMENT * 20), ModePoses.NECROZMA_MOMENT);
        }
        ball(g.pose().last().pose(), at[0], at[1], at[2], t);
    }

    /** The ball of light's {x, y, radius} in a measured box's units, as Light That Burns the Sky has it at NECROZMA_MOMENT. */
    private static float @Nullable [] ballAt(float[] b) {
        if (b.length < 13 || Float.isNaN(b[5]) || Float.isNaN(b[7])) return null;
        double age = ModePoses.NECROZMA_MOMENT * 20;
        float scale = b[4];
        float mouthX = b[7] + MOUTH_TIP * (b[7] - b[5]), mouthY = b[8] + MOUTH_TIP * (b[8] - b[6]);
        double half = BurnsSkyTimeline.ballRadius(age) * BurnsSkyTimeline.BALL_OUTER;
        double angle = BurnsSkyTimeline.HOLD_ANGLE;
        double reach = half * (Math.sin(angle) + Math.sqrt(2) * Math.cos(angle));
        float out = (float) ((reach + BurnsSkyTimeline.HEAD_GAP) * BurnsSkyTimeline.outOfMouth(age)) * scale;
        float c = (float) Math.cos(angle), sn = (float) Math.sin(angle);
        return new float[] {mouthX + (b[9] * c + b[11] * sn) * out, mouthY + (b[10] * c + b[12] * sn) * out,
                (float) BurnsSkyTimeline.ballRadius(age) * scale};
    }

    /** The ball of light Ultra Necrozma holds overhead, drawn as Light That Burns the Sky draws it, with culling off. */
    private void ball(Matrix4f m, float cx, float cy, float radius, float t) {
        float pulse = 0.85f + 0.15f * wave(t, 3, 0.5f);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        RenderSystem.disableDepthTest();
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, BALL_GLOW);
        BufferBuilder glow = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        float outer = radius * BALL_SHELLS[4];
        sprite(glow, m, cx, cy, outer * 1.9f, BALL_LIME, 0.22f * pulse);
        sprite(glow, m, cx, cy, outer * 1.25f, BALL_CHARTREUSE, 0.55f * pulse);
        MeshData built = glow.build();
        if (built != null) BufferUploader.drawWithShader(built);
        RenderSystem.setShaderTexture(0, BALL_CUBE);
        int frame = Math.floorMod(Mth.floor(t * 20 / 3), 4);
        RenderSystem.defaultBlendFunc();
        BufferBuilder core = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        cube(core, m, cx, cy, radius * BALL_SHELLS[0], TAU * BALL_SPINS[0] * t / LOOP, 0, new float[] {1, 1, 1}, 1);
        built = core.build();
        if (built != null) BufferUploader.drawWithShader(built);
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        BufferBuilder shells = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        for (int s = 1; s < BALL_SHELLS.length; s++) {
            boolean last = s == BALL_SHELLS.length - 1;
            cube(shells, m, cx, cy, radius * BALL_SHELLS[s], TAU * BALL_SPINS[s] * t / LOOP, last ? 1 : 4 * s + frame,
                    last ? BALL_LIME : new float[] {1, 1, 1}, BALL_LIGHT[s] * pulse);
        }
        built = shells.build();
        if (built != null) BufferUploader.drawWithShader(built);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.enableDepthTest();
        RenderSystem.enableCull();
    }

    private static void sprite(BufferBuilder buffer, Matrix4f m, float cx, float cy, float half, float[] c, float a) {
        buffer.addVertex(m, cx - half, cy - half, 0).setUv(0, 0).setColor(c[0], c[1], c[2], a);
        buffer.addVertex(m, cx - half, cy + half, 0).setUv(0, 1).setColor(c[0], c[1], c[2], a);
        buffer.addVertex(m, cx + half, cy + half, 0).setUv(1, 1).setColor(c[0], c[1], c[2], a);
        buffer.addVertex(m, cx + half, cy - half, 0).setUv(1, 0).setColor(c[0], c[1], c[2], a);
    }

    /** A cube of half size half turned spin about the upright and tipped BALL_TILT towards the viewer, its faces tile. */
    private static void cube(BufferBuilder buffer, Matrix4f m, float cx, float cy, float half, float spin, int tile, float[] c,
                             float a) {
        float u0 = (tile % 4) / 4f, v0 = (tile / 4) / 4f, u1 = u0 + 0.25f, v1 = v0 + 0.25f;
        float cos = Mth.cos(spin), sin = Mth.sin(spin), tc = Mth.cos(BALL_TILT), ts = Mth.sin(BALL_TILT);
        float[][] corners = new float[8][2];
        for (int i = 0; i < 8; i++) {
            float x = (i & 1) == 0 ? -half : half, y = (i & 2) == 0 ? -half : half, z = (i & 4) == 0 ? -half : half;
            float rx = x * cos + z * sin, rz = -x * sin + z * cos;
            float ry = y * tc - rz * ts;
            corners[i][0] = cx + rx;
            corners[i][1] = cy - ry;
        }
        int[][] faces = {{0, 1, 3, 2}, {4, 5, 7, 6}, {0, 1, 5, 4}, {2, 3, 7, 6}, {0, 2, 6, 4}, {1, 3, 7, 5}};
        for (int[] f : faces) {
            buffer.addVertex(m, corners[f[0]][0], corners[f[0]][1], 0).setUv(u0, v1).setColor(c[0], c[1], c[2], a);
            buffer.addVertex(m, corners[f[1]][0], corners[f[1]][1], 0).setUv(u1, v1).setColor(c[0], c[1], c[2], a);
            buffer.addVertex(m, corners[f[2]][0], corners[f[2]][1], 0).setUv(u1, v0).setColor(c[0], c[1], c[2], a);
            buffer.addVertex(m, corners[f[3]][0], corners[f[3]][1], 0).setUv(u0, v0).setColor(c[0], c[1], c[2], a);
        }
    }

    private static @Nullable Species species(String name) {
        Species s = PokemonSpecies.getByName(name);
        return s != null && s.getImplemented() ? s : null;
    }

    /** Turns a measured box (ModePoses.bounds) into {scale, x, y} for the drawing. */
    private interface Framer {
        float[] frame(float[] bounds);
    }

    /**
     * Draws a Pokemon as Cobblemon's summary screen does, in its ModePoses pose, fitted into a boxW by boxH box centred on
     * cx, cy. Returns where it was drawn, {left, top, right, bottom, head x, head y}, or null until it has been measured.
     */
    private float @Nullable [] model(GuiGraphics g, float t, String key, String name, Set<String> aspects, PoseType poseType,
                                     float cx, float cy, float boxW, float boxH, float z, float yaw, float[] grade) {
        return model(g, t, key, name, aspects, poseType, cx, cy, boxW, boxH, z, yaw, grade, null);
    }

    private float @Nullable [] model(GuiGraphics g, float t, String key, String name, Set<String> aspects, PoseType poseType,
                                     float cx, float cy, float boxW, float boxH, float z, float yaw, float[] grade,
                                     @Nullable Framer framer) {
        Species species = species(name);
        if (species == null || boxW < 4 || boxH < 4) return null;
        FloatingState state = states.computeIfAbsent(key, k -> {
            FloatingState made = new FloatingState();
            Set<String> all = new java.util.HashSet<>(aspects);
            if (Math.random() < SHINY_CHANCE) all.add("shiny");
            made.setCurrentAspects(all);
            return made;
        });
        Quaternionf rotation = QuaternionUtilsKt.fromEulerXYZDegrees(new Quaternionf(), new Vector3f(LOW_ANGLE, yaw, 0));
        PoseStack pose = g.pose();
        ModePoses.hold(state, name, t, rotation);
        float[] bounds = ModePoses.bounds(state);
        if (bounds == null) {
            g.enableScissor(0, 0, 0, 0);
            pose.pushPose();
            pose.translate(cx, cy, z);
            PokemonGuiUtilsKt.drawProfilePokemon(species.getResourceIdentifier(), pose, new Quaternionf(rotation), poseType,
                    state, 0f, 20f, ProfileTransformType.SUMMARY, false, true, 1f, 1f, 1f, 1f, 0f, 0f, BLOCK_LIGHT);
            pose.popPose();
            MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
            buffers.endBatch();
            g.disableScissor();
            bounds = ModePoses.bounds(state);
        }
        float k, kz, ox, oy;
        float[] drawn = null;
        if (bounds != null) {
            if (framer != null) {
                float[] f = framer.frame(bounds);
                k = f[0];
                ox = f[1];
                oy = f[2];
            } else {
                k = Math.min(boxW / (20 * (bounds[2] - bounds[0])), boxH / (20 * (bounds[3] - bounds[1])));
                ox = cx - k * 10 * (bounds[0] + bounds[2]);
                oy = cy - k * 10 * (bounds[1] + bounds[3]);
            }
            kz = k * bounds[4] * bounds[4];
            drawn = new float[] {ox + k * 20 * bounds[0], oy + k * 20 * bounds[1], ox + k * 20 * bounds[2], oy + k * 20 * bounds[3],
                    ox + k * 20 * bounds[5], oy + k * 20 * bounds[6]};
            if (logged.add(key)) {
                Wormholes.LOGGER.debug("Mode screen: {} fitted into {}x{} at {},{}: drawn {},{} to {},{} (scale {})", key,
                        Math.round(boxW), Math.round(boxH), Math.round(cx), Math.round(cy), Math.round(drawn[0]),
                        Math.round(drawn[1]), Math.round(drawn[2]), Math.round(drawn[3]), bounds[4]);
            }
        } else {
            if (logged.add(key)) Wormholes.LOGGER.warn("Mode screen: {} could not be measured; drawn at a guessed size", key);
            float box = Math.min(boxW, boxH) * 0.6f;
            k = box / 33f;
            kz = k * 0.1f;
            ox = cx;
            oy = cy - box / 2f - 5 * k;
        }
        pose.pushPose();
        pose.translate(ox, oy, z);
        pose.scale(k, k, kz);
        PokemonGuiUtilsKt.drawProfilePokemon(species.getResourceIdentifier(), pose, new Quaternionf(rotation), poseType, state, frameTicks,
                20f, ProfileTransformType.SUMMARY, false, true, grade[0], grade[1], grade[2], 1f, 0f, 0f, BLOCK_LIGHT);
        pose.popPose();
        ModePoses.release();
        return drawn;
    }

    private int from(boolean left, int row) {
        return left ? px : seam[row];
    }

    private int to(boolean left, int row) {
        return left ? seam[row] : px + pw;
    }

    /** Far stars, smoke and clouds, then a near layer of the same clouds, bigger, faster and moving more with the mouse. */
    private void background(Matrix4f m, boolean left, float t, float[] middle, float[] smoke, float[] cloud, float stars) {
        int texel = Math.max(1, Math.round(ph / 90f));
        rows(m, UltraTunnelTextures.PLAIN, false, left, 0, 0, 1, 1, middle[0], middle[1], middle[2], 1f);
        float drift = t / LOOP;
        float sx = -lookX * 2, sy = -lookY * 1.5f;
        float side = left ? 1 : -1;
        rows(m, WarpTextures.STARFIELD, true, left, side * drift + sx / (64f * texel), sy / (64f * texel),
                64f * texel, 64f * texel, 0.8f, 0.88f, 1f, stars);
        rows(m, UltraTunnelTextures.SMOKE, false, left, side * drift + 2 * sx / (192f * texel), 2 * sy / (128f * texel),
                192f * texel, 128f * texel, smoke[0], smoke[1], smoke[2], 0.85f);
        rows(m, WarpTextures.CLOUD, true, left, side * 2 * drift + 3 * sx / (128f * texel), drift + 3 * sy / (128f * texel),
                128f * texel, 128f * texel, cloud[0], cloud[1], cloud[2], 0.8f);
        rows(m, WarpTextures.CLOUD, true, left, side * 3 * drift + 6 * sx / (256f * texel) + 0.5f, -drift + 6 * sy / (256f * texel),
                256f * texel, 256f * texel, cloud[0] * 1.6f, cloud[1] * 1.6f, cloud[2] * 1.6f, 0.35f);
    }

    /** One textured layer over a half, one GUI row at a time up to the bolt; the texture repeats every tileW by tileH. */
    private void rows(Matrix4f m, ResourceLocation texture, boolean additive, boolean left, float u0, float v0, float tileW, float tileH,
                      float r, float g, float b, float a) {
        begin(texture, additive);
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        for (int row = 0; row < ph; row++) {
            int x0 = from(left, row), x1 = to(left, row), y0 = py + row;
            if (x1 <= x0) continue;
            float ua = u0 + (x0 - px) / tileW, ub = u0 + (x1 - px) / tileW, va = v0 + row / tileH, vb = v0 + (row + 1) / tileH;
            buffer.addVertex(m, x0, y0, 0).setUv(ua, va).setColor(r, g, b, a);
            buffer.addVertex(m, x0, y0 + 1, 0).setUv(ua, vb).setColor(r, g, b, a);
            buffer.addVertex(m, x1, y0 + 1, 0).setUv(ub, vb).setColor(r, g, b, a);
            buffer.addVertex(m, x1, y0, 0).setUv(ub, va).setColor(r, g, b, a);
        }
        end(buffer);
    }

    private static void begin(ResourceLocation texture, boolean additive) {
        AbstractTexture tex = Minecraft.getInstance().getTextureManager().getTexture(texture);
        tex.setFilter(false, false);
        tex.bind();
        RenderSystem.texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL11.GL_REPEAT);
        RenderSystem.texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL11.GL_REPEAT);
        RenderSystem.setShaderTexture(0, texture);
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.disableDepthTest();
        RenderSystem.enableBlend();
        if (additive) RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        else RenderSystem.defaultBlendFunc();
    }

    private static void end(BufferBuilder buffer) {
        MeshData built = buffer.build();
        if (built != null) BufferUploader.drawWithShader(built);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.enableDepthTest();
    }

    /** The ride's star sprite drifting across a half towards the bolt, faded out where it wraps and near the bolt. */
    private void motes(Matrix4f m, boolean left, float t) {
        begin(WarpTextures.STAR, true);
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        float[] c = left ? BLUE : GOLD;
        for (int i = 0; i < MOTES; i++) {
            int seed = left ? i : i + 100;
            float along = frac(hash(seed, 1) + (1 + (i & 1)) * t / LOOP);
            float across = frac(hash(seed, 2) + 0.03f * wave(t, 1 + i % 3, hash(seed, 3) * TAU));
            float fx = left ? along : 1 - along;
            int x = Math.round(px + fx * pw * 0.5f + (left ? 0 : pw * 0.5f)) - 2, y = Math.round(py + across * (ph - 5));
            int row = Mth.clamp(y + 2 - py, 0, ph - 1);
            float gap = left ? seam[row] - (x + 5) : x - seam[row];
            float a = Mth.sin(along * Mth.PI) * Mth.clamp(gap / 10f, 0, 1) * (0.35f + 0.25f * hash(seed, 4));
            if (a <= 0.01f) continue;
            buffer.addVertex(m, x, y, 0).setUv(0, 0).setColor(c[0], c[1], c[2], a);
            buffer.addVertex(m, x, y + 5, 0).setUv(0, 1).setColor(c[0], c[1], c[2], a);
            buffer.addVertex(m, x + 5, y + 5, 0).setUv(1, 1).setColor(c[0], c[1], c[2], a);
            buffer.addVertex(m, x + 5, y, 0).setUv(1, 0).setColor(c[0], c[1], c[2], a);
        }
        end(buffer);
    }

    /** Covers one half with depth only, MARGIN short of the bolt, so what is drawn next stays on the other side. */
    private void mask(Matrix4f m, boolean coverLeft) {
        RenderSystem.colorMask(false, false, false, false);
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_ALWAYS);
        RenderSystem.depthMask(true);
        RenderSystem.setShader(GameRenderer::getPositionShader);
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
        for (int row = 0; row < ph; row++) {
            int x0 = coverLeft ? px : seam[row] + MARGIN, x1 = coverLeft ? seam[row] - MARGIN : px + pw, y0 = py + row;
            if (x1 <= x0) continue;
            buffer.addVertex(m, x0, y0, MASK_Z);
            buffer.addVertex(m, x0, y0 + 1, MASK_Z);
            buffer.addVertex(m, x1, y0 + 1, MASK_Z);
            buffer.addVertex(m, x1, y0, MASK_Z);
        }
        MeshData built = buffer.build();
        if (built != null) BufferUploader.drawWithShader(built);
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.colorMask(true, true, true, true);
    }

    /** Light streaming at the bolt from both sides as the tunnel's pixel streaks, fading out at the bolt. */
    private void streaks(Matrix4f m, float t) {
        fills(buffer -> {
            for (int i = 0; i < STREAKS * 2; i++) {
                boolean left = i < STREAKS;
                float along = frac(hash(i, 81) + (2 + i % 3) * t / LOOP);
                int row = Mth.clamp((int) ((0.1f + 0.75f * hash(i, 82)) * ph), 0, ph - 1);
                int edge = seam[row];
                float startX = left ? px + pw * 0.22f : px + pw * 0.78f;
                int x = Math.round(Mth.lerp(along * along, startX, edge));
                int length = 6 + Math.round(hash(i, 83) * 26 * (0.4f + along));
                float a = Mth.sin(along * Mth.PI) * (0.25f + 0.3f * hash(i, 84));
                float[] c = left ? new float[]{0.78f, 0.9f, 1f} : prism(i);
                int y = py + row;
                if (left) {
                    int x1 = Math.min(x, edge - 2);
                    rect(buffer, m, x1 - length, y, length, 1, c[0], c[1], c[2], a);
                } else {
                    int x0 = Math.max(x, edge + 3);
                    rect(buffer, m, x0, y, length, 1, c[0], c[1], c[2], a);
                }
            }
        }, true);
    }

    private static float[] prism(int i) {
        if (i % 5 != 0) return GOLD;
        int rgb = Mth.hsvToRgb(hash(i, 85), 0.55f, 1f);
        return new float[]{(rgb >> 16 & 0xFF) / 255f, (rgb >> 8 & 0xFF) / 255f, (rgb & 0xFF) / 255f};
    }

    /** Near specks: bigger pixel squares drifting fast towards the bolt in front of everything, moving most with the mouse. */
    private void specks(Matrix4f m, float t) {
        fills(buffer -> {
            for (int i = 0; i < SPECKS * 2; i++) {
                boolean left = i < SPECKS;
                float along = frac(hash(i, 91) + (2 + i % 2) * t / LOOP);
                float fx = left ? along * 0.5f : 1 - along * 0.5f;
                int size = 2 + (int) (hash(i, 92) * 2);
                int x = Math.round(px + fx * pw - lookX * 8), y = Math.round(py + (0.05f + 0.9f * hash(i, 93)) * ph - lookY * 6
                        + 6 * wave(t, 1 + i % 2, hash(i, 94) * TAU));
                int row = Mth.clamp(y - py, 0, ph - 1);
                float gap = left ? seam[row] - (x + size) : x - seam[row];
                float a = Mth.sin(along * Mth.PI) * Mth.clamp(gap / 12f, 0, 1) * 0.45f;
                float[] c = left ? BLUE : GOLD;
                rect(buffer, m, x, y, size, size, c[0], c[1], c[2], a);
            }
        }, true);
    }

    /** One half's dark band, from the bottom third down to just under its text, with pixel-stepped edges. */
    private void band(Matrix4f m, boolean left) {
        int top = bandTop(py, ph) - py;
        int end = (left ? bandEndLeft : bandEndRight) < 0 ? ph : Mth.clamp((left ? bandEndLeft : bandEndRight) - py, top + 8, ph);
        fills(buffer -> {
            for (int row = Math.max(0, top); row < end; row++) {
                int step = Math.min(row - top, end - 1 - row) / 2;
                float alpha = step >= BAND_STEPS ? BAND_ALPHA : BAND_ALPHA * (step + 1) / (BAND_STEPS + 1);
                int x0 = from(left, row), x1 = to(left, row);
                rect(buffer, m, x0, py + row, x1 - x0, 1, 0.02f, 0.02f, 0.035f, alpha);
            }
        }, false);
    }

    /** Greys the half that is not shown by drawing its rows back through the mode_grey shader. */
    private void greyscale(Matrix4f m) {
        ShaderInstance shader = greyShader;
        if (shader == null || greyLeft <= 0.004f && greyRight <= 0.004f) return;
        Minecraft mc = Minecraft.getInstance();
        RenderTarget main = mc.getMainRenderTarget();
        if (copy == null) copy = new TextureTarget(main.width, main.height, false, Minecraft.ON_OSX);
        else if (copy.width != main.width || copy.height != main.height) copy.resize(main.width, main.height, Minecraft.ON_OSX);
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.frameBufferId);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, copy.frameBufferId);
        GlStateManager._glBlitFrameBuffer(0, 0, main.width, main.height, 0, 0, copy.width, copy.height,
                GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        main.bindWrite(true);
        double scale = mc.getWindow().getGuiScale();
        float su = (float) (scale / main.width), sv = (float) (scale / main.height);
        RenderSystem.setShader(() -> shader);
        RenderSystem.setShaderTexture(0, copy.getColorTextureId());
        RenderSystem.disableBlend();
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        for (int side = 0; side < 2; side++) {
            boolean left = side == 0;
            float amount = left ? greyLeft : greyRight;
            if (amount <= 0.004f) continue;
            for (int row = 0; row < ph; row++) {
                int x0 = from(left, row), x1 = to(left, row), y0 = py + row;
                if (x1 <= x0) continue;
                buffer.addVertex(m, x0, y0, 0).setUv(x0 * su, 1 - y0 * sv).setColor(1, 1, 1, amount);
                buffer.addVertex(m, x0, y0 + 1, 0).setUv(x0 * su, 1 - (y0 + 1) * sv).setColor(1, 1, 1, amount);
                buffer.addVertex(m, x1, y0 + 1, 0).setUv(x1 * su, 1 - (y0 + 1) * sv).setColor(1, 1, 1, amount);
                buffer.addVertex(m, x1, y0, 0).setUv(x1 * su, 1 - y0 * sv).setColor(1, 1, 1, amount);
            }
        }
        MeshData built = buffer.build();
        if (built != null) BufferUploader.drawWithShader(built);
    }

    private void shade(Matrix4f m, boolean left, float alpha) {
        if (alpha <= 0.004f) return;
        fills(buffer -> {
            for (int row = 0; row < ph; row++) {
                int x0 = from(left, row), x1 = to(left, row);
                rect(buffer, m, x0, py + row, x1 - x0, 1, 0, 0, 0, alpha);
            }
        }, false);
    }

    /** The bolt: a solid white line BOLT_WIDTH pixels wide, with a pulsing blue and gold glow either side. */
    private void bolt(Matrix4f m, float t) {
        float pulse = 0.8f + 0.2f * wave(t, 3, 0);
        fills(buffer -> {
            for (int row = 0; row < ph; row++) {
                int a = seam[row], b = seam[Math.min(ph - 1, row + 1)];
                int lo = Math.min(a, b) - BOLT_WIDTH / 2, hi = Math.max(a, b) + BOLT_WIDTH / 2;
                for (int i = 0; i < GLOW.length; i++) {
                    float light = GLOW[i] * pulse;
                    rect(buffer, m, lo - (i + 1) * GLOW_STEP, py + row, GLOW_STEP, 1, BLUE[0], BLUE[1], BLUE[2], light);
                    rect(buffer, m, hi + 1 + i * GLOW_STEP, py + row, GLOW_STEP, 1, GOLD[0], GOLD[1], GOLD[2], light);
                }
            }
        }, true);
        fills(buffer -> {
            for (int row = 0; row < ph; row++) {
                int a = seam[row], b = seam[Math.min(ph - 1, row + 1)];
                int lo = Math.min(a, b) - BOLT_WIDTH / 2, hi = Math.max(a, b) + BOLT_WIDTH / 2;
                rect(buffer, m, lo, py + row, hi - lo + 1, 1, 1, 1, 1, 1);
            }
        }, false);
    }

    private interface Fill {
        void into(BufferBuilder buffer);
    }

    private static void fills(Fill fill, boolean additive) {
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.enableBlend();
        if (additive) RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        else RenderSystem.defaultBlendFunc();
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        fill.into(buffer);
        MeshData built = buffer.build();
        if (built != null) BufferUploader.drawWithShader(built);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }

    private static void rect(BufferBuilder buffer, Matrix4f m, int x, int y, int w, int h, float r, float g, float b, float a) {
        if (a <= 0.004f || w <= 0 || h <= 0) return;
        buffer.addVertex(m, x, y, 0).setColor(r, g, b, a);
        buffer.addVertex(m, x, y + h, 0).setColor(r, g, b, a);
        buffer.addVertex(m, x + w, y + h, 0).setColor(r, g, b, a);
        buffer.addVertex(m, x + w, y, 0).setColor(r, g, b, a);
    }
}
