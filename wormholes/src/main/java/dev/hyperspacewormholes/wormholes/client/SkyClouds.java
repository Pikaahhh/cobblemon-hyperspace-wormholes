package dev.hyperspacewormholes.wormholes.client;

import com.mojang.blaze3d.platform.GlStateManager.*;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import dev.hyperspacewormholes.wormholes.Wormholes;
import dev.hyperspacewormholes.wormholes.client.render.Draw;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.*;
import net.minecraft.resources.*;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;

public final class SkyClouds {
    public static final float FOG_START = 80, FOG_END = 260;
    private static final ResourceLocation TEXTURE = ResourceLocation.withDefaultNamespace("textures/environment/clouds.png");
    private static final float CELL = 12;
    private static final float THICKNESS = 1.5f;
    private static final int TILE = 8;
    private static final float TEXEL = 1 / 256f;
    private static final int WRAP = 2048;
    private static final float EDGE = 1 / 1024f;
    private static final double COLOUR_CHANGE = 2.0E-4;
    private static final double[][] SHIFTS =
            {{0.3, 0.3}, {1003.3, 497.3}, {351.3, 1879.3}, {2291.3, 1163.3}, {1571.3, 2531.3}};
    // A spot in Minecraft's cloud texture with no holes near it
    private static final float SOLID_U = 59.5f / 256, SOLID_V = 87.5f / 256;
    private static final int SOLID_RADIUS = 32;
    private static final float FLASH_MIX = 0.45f;
    private static final float DRIFT = 0.05f;
    private static final float[] FLASH = Draw.toRgb(0x8FB0D8);
    // 0x152037 but brighter because the bottom of clouds gets drawn darker
    private static final Vec3 STORM = new Vec3(0x15 / 255f / 0.7f, 0x20 / 255f / 0.7f, 0x37 / 255f / 0.7f);
    private static final int[][] CORNERS = {{0, 0}, {1, 0}, {1, 1}, {0, 1}};
    private static final Map<ResourceKey<Level>, Deck> DECKS = Map.of(
            Wormholes.WILDS_CLIFF, new Deck(false, 53.2f, 0.75f, 59.2f, 57.7f, 56.2f, 54.7f, 53.2f),
            Wormholes.ULTRA_PLANT, new Deck(true, 177.2f, 0.8f, 168.2f, 169.7f, 171.2f, 172.7f, 174.2f));

    private static final class Deck {
        final boolean stormy;
        final float solidTop;
        final float alpha;
        final List<Layer> layers = new ArrayList<>();
        final VertexBuffer solid = new VertexBuffer(VertexBuffer.Usage.STATIC);
        Vec3 solidColour = new Vec3(-1, -1, -1);

        Deck(boolean stormy, float solidTop, float alpha, float... heights) {
            this.stormy = stormy;
            this.solidTop = solidTop;
            this.alpha = alpha;
            for (int i = 0; i < heights.length; i++) {
                layers.add(new Layer(heights[i], SHIFTS[i][0], SHIFTS[i][1]));
            }
        }
    }

    private static final class Layer {
        final float baseY;
        final double shiftX, shiftZ;
        final VertexBuffer mesh = new VertexBuffer(VertexBuffer.Usage.STATIC);
        int cellX = Integer.MIN_VALUE;
        int cellY;
        int cellZ;
        Vec3 colour = Vec3.ZERO;

        Layer(float base, double shiftX, double shiftZ) {
            this.baseY = base;
            this.shiftX = shiftX;
            this.shiftZ = shiftZ;
        }

        boolean isOutdated(int newX, int newY, int newZ, Vec3 newColour) {
            return cellX != newX || cellY != newY || cellZ != newZ || colour.distanceToSqr(newColour) > COLOUR_CHANGE;
        }
    }

    private enum Side {
        BOTTOM(0.7f, 0, -1, 0, TILE, 0, 0, 0, -TILE),
        TOP(1f, 0, 1, 0, TILE, 0, 0, 0, -TILE),
        WEST(0.9f, -1, 0, 0, 0, THICKNESS, 0, 0, -TILE),
        EAST(0.9f, 1, 0, 0, 0, THICKNESS, 0, 0, -TILE),
        NORTH(0.8f, 0, 0, -1, TILE, 0, 0, -THICKNESS, 0),
        SOUTH(0.8f, 0, 0, 1, -TILE, 0, 0, -THICKNESS, 0);

        final float shade;
        final Vector3f normal;
        final Vector3f across;
        final Vector3f down;

        Side(float shade, int nx, int ny, int nz, float acrossX, float acrossY, float downX, float downY, float downZ) {
            this.shade = shade;
            normal = new Vector3f(nx, ny, nz);
            across = new Vector3f(acrossX, acrossY, 0);
            down = new Vector3f(downX, downY, downZ);
        }
    }

    public static void render(RenderLevelStageEvent event) {
        ClientLevel level = Minecraft.getInstance().level;
        Deck deck = DECKS.get(level.dimension());
        if (deck == null) return;
        Vec3 cam = event.getCamera().getPosition();
        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 colour = getColour(deck, level, partialTick);
        double drift = deck.stormy ? (level.getGameTime() + (double) partialTick) * DRIFT : 0;
        deck.layers.sort(Comparator.comparingDouble(layer -> -Math.abs(layer.baseY + THICKNESS / 2 - cam.y)));

        FogRenderer.levelFogColor();
        RenderSystem.setShader(GameRenderer::getRendertypeCloudsShader);
        RenderSystem.setShaderTexture(0, TEXTURE);
        RenderSystem.setShaderColor(1, 1, 1, 1);
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(SourceFactor.SRC_ALPHA, DestFactor.ONE_MINUS_SRC_ALPHA,
                SourceFactor.ONE, DestFactor.ONE_MINUS_SRC_ALPHA);
        RenderSystem.disableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);

        if (deck.solidColour.distanceToSqr(colour) > COLOUR_CHANGE) buildSolid(deck, colour);
        deck.solid.bind();
        draw(deck.solid, getView(0, (float) (deck.solidTop - cam.y), 0));
        for (Layer layer : deck.layers) drawLayer(deck, layer, cam, drift, colour);

        VertexBuffer.unbind();
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        RenderSystem.defaultBlendFunc();
    }

    private static Vec3 getColour(Deck deck, ClientLevel level, float partialTick) {
        Vec3 base = deck.stormy ? STORM : level.getCloudColor(partialTick);
        float flash = deck.stormy && level.getSkyFlashTime() > 0 ? FLASH_MIX : 0;
        return new Vec3(Mth.lerp(flash, base.x, FLASH[0]), Mth.lerp(flash, base.y, FLASH[1]), Mth.lerp(flash, base.z, FLASH[2]));
    }

    private static Matrix4f getView(float x, float y, float z) {
        return new Matrix4f(RenderSystem.getModelViewMatrix()).scale(CELL, 1, CELL).translate(x, y, z);
    }

    private static void draw(VertexBuffer mesh, Matrix4f view) {
        mesh.drawWithShader(view, RenderSystem.getProjectionMatrix(), RenderSystem.getShader());
    }

    private static void buildSolid(Deck deck, Vec3 colour) {
        BufferBuilder buffer = Tesselator.getInstance()
                .begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL);
        for (int x = -SOLID_RADIUS; x < SOLID_RADIUS; x++) {
            for (int z = -SOLID_RADIUS; z < SOLID_RADIUS; z++) {
                addTile(buffer, x, 0, z, colour, Side.TOP);
                addTile(buffer, x, -THICKNESS, z, colour, Side.BOTTOM);
            }
        }
        deck.solid.bind();
        deck.solid.upload(buffer.buildOrThrow());
        deck.solidColour = colour;
    }

    private static void addTile(BufferBuilder buffer, int x, float y, int z, Vec3 colour, Side side) {
        for (int[] corner : CORNERS) {
            buffer.addVertex(x + corner[0], y, z + 1 - corner[1]).setUv(SOLID_U, SOLID_V)
                    .setColor((float) colour.x * side.shade, (float) colour.y * side.shade, (float) colour.z * side.shade, 1f)
                    .setNormal(0, side.normal.y, 0);
        }
    }

    private static void drawLayer(Deck deck, Layer layer, Vec3 cam, double drift, Vec3 colour) {
        double height = layer.baseY - cam.y;
        double u = (cam.x + drift + layer.shiftX) / CELL;
        double v = (cam.z + layer.shiftZ) / CELL;
        u -= Mth.floor(u / WRAP) * WRAP;
        v -= Mth.floor(v / WRAP) * WRAP;
        int cellX = Mth.floor(u);
        int cellY = Mth.floor(height / THICKNESS);
        int cellZ = Mth.floor(v);
        if (layer.isOutdated(cellX, cellY, cellZ, colour)) {
            layer.cellX = cellX;
            layer.cellY = cellY;
            layer.cellZ = cellZ;
            layer.colour = colour;
            layer.mesh.bind();
            layer.mesh.upload(new Mesh(layer, deck.alpha).build());
            VertexBuffer.unbind();
        }
        Matrix4f view = getView(-(float) (u - cellX), (float) (height - cellY * THICKNESS), -(float) (v - cellZ));
        layer.mesh.bind();
        // Fill in the depth first or clouds in one layer show through each other
        RenderSystem.colorMask(false, false, false, false);
        draw(layer.mesh, view);
        RenderSystem.colorMask(true, true, true, true);
        draw(layer.mesh, view);
    }

    private record Mesh(Layer layer, float alpha, BufferBuilder buffer) {
        Mesh(Layer layer, float alpha) {
            this(layer, alpha, Tesselator.getInstance()
                    .begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL));
        }

        MeshData build() {
            float y = layer.cellY * THICKNESS;
            float top = y + THICKNESS;
            for (int cx = -3; cx <= 4; cx++) {
                for (int cz = -3; cz <= 4; cz++) {
                    int x = cx * TILE;
                    int z = cz * TILE;
                    if (y > -5) addFace(Side.BOTTOM, x, y, z + TILE, 0, 0);
                    if (y <= 5) addFace(Side.TOP, x, top - EDGE, z + TILE, 0, 0);
                    for (int s = 0; s < TILE; s++) {
                        float far = s + 1 - EDGE;
                        if (cx > -1) addFace(Side.WEST, x + s, y, z + TILE, 0.5f, 0);
                        if (cx <= 1) addFace(Side.EAST, x + far, y, z + TILE, EDGE - 0.5f, 0);
                        if (cz > -1) addFace(Side.NORTH, x, top, z + s, 0, 0.5f);
                        if (cz <= 1) addFace(Side.SOUTH, x + TILE, top, z + far, 0, EDGE - 0.5f);
                    }
                }
            }
            return buffer.buildOrThrow();
        }

        // The thin sides flicker unless it reads the middle of each pixel
        private void addFace(Side side, float x, float y, float z, float shiftU, float shiftV) {
            float r = (float) layer.colour.x * side.shade;
            float g = (float) layer.colour.y * side.shade;
            float b = (float) layer.colour.z * side.shade;
            for (int[] corner : CORNERS) {
                float cornerX = x + side.across.x * corner[0] + side.down.x * corner[1];
                float cornerY = y + side.across.y * corner[0] + side.down.y * corner[1];
                float cornerZ = z + side.across.z * corner[0] + side.down.z * corner[1];
                float u = (cornerX + shiftU) * TEXEL + layer.cellX * TEXEL;
                float v = (cornerZ + shiftV) * TEXEL + layer.cellZ * TEXEL;
                buffer.addVertex(cornerX, cornerY, cornerZ).setUv(u, v)
                        .setColor(r, g, b, alpha).setNormal(side.normal.x, side.normal.y, side.normal.z);
            }
        }
    }
}
