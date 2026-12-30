package dev.hyperspacewormholes.hyperspace;

import com.mojang.blaze3d.vertex.*;
import java.util.function.Function;
import net.minecraft.Util;
import net.minecraft.client.renderer.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

// Everything is in pixels here, 16 to a block
record RiftCanvas(Matrix4f matrix, MultiBufferSource buffers) {
    static final float PIXEL = 1 / 16f;
    private static final float UV_INSET = 0.01f;
    private static final float MIN_ALPHA = 0.004f;

    // The hole ones have a row for every even size up to RiftEffects.MAX_HOLE_SIZE and the columns are the animation
    static final Tex HOLE = new Tex("hole", 768, 1104, 48);
    static final Tex HOLE_GLOW = new Tex("hole_glow", 768, 1104, 48);
    static final Tex POINT = new Tex("point", 1152, 1104, 48);
    static final Tex RGB = new Tex("rgb", 448, 672, 56);
    static final Tex WAVE = new Tex("wave", 1024, 64, 64);
    static final Tex GATE = new Tex("gate", 320, 960, 80);
    static final Tex WHITE = new Tex("white", 4, 4, 4);
    private static final Function<Tex, RenderType> RENDER_TYPES = Util.memoize(RiftCanvas::createRenderType);

    record Tex(String name, int width, int height, int cellSize) {
        ResourceLocation id() {
            return Hyperspace.id("textures/effect/rift/" + name + ".png");
        }

        int getColumn(float time, int ticksPerFrame, int offset) {
            return Math.floorMod((int) (time / ticksPerFrame) + offset, width / cellSize);
        }
    }

    private static RenderType createRenderType(Tex tex) {
        boolean glows = tex != HOLE;
        return RenderType.create(glows ? "hyperspace_rift_light" : "hyperspace_rift_shade", DefaultVertexFormat.POSITION_TEX_COLOR,
                VertexFormat.Mode.QUADS, 1536, false, true, RenderType.CompositeState.builder()
                        .setShaderState(new RenderStateShard.ShaderStateShard(GameRenderer::getPositionTexColorShader))
                        .setTextureState(new RenderStateShard.TextureStateShard(tex.id(), false, false))
                        .setTransparencyState(glows ? RenderStateShard.LIGHTNING_TRANSPARENCY : RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                        .setCullState(RenderStateShard.NO_CULL)
                        .setDepthTestState(RenderStateShard.LEQUAL_DEPTH_TEST)
                        .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                        .createCompositeState(false));
    }

    void drawCell(Tex tex, int column, int row, int dx, int dy, float z, float[] tint, float alpha) {
        float u0 = (column * tex.cellSize + UV_INSET) / tex.width;
        float u1 = ((column + 1) * tex.cellSize - UV_INSET) / tex.width;
        float v0 = (row * tex.cellSize + UV_INSET) / tex.height;
        float v1 = ((row + 1) * tex.cellSize - UV_INSET) / tex.height;
        drawSquare(tex, dx - tex.cellSize / 2f, dy - tex.cellSize / 2f, tex.cellSize, u0, v0, u1, v1, z, tint, alpha);
    }

    void drawSquare(Tex tex, float x, float y, int size, float u0, float v0, float u1, float v1, float z, float[] tint, float alpha) {
        if (alpha <= MIN_ALPHA) return;
        VertexConsumer consumer = buffers.getBuffer(RENDER_TYPES.apply(tex));
        float left = x * PIXEL;
        float right = (x + size) * PIXEL;
        float bottom = y * PIXEL;
        float top = (y + size) * PIXEL;
        int colour = Mth.clamp(Math.round(alpha * 255), 0, 255) << 24 | Math.round(tint[0] * 255) << 16
                | Math.round(tint[1] * 255) << 8 | Math.round(tint[2] * 255);
        consumer.addVertex(matrix, left, bottom, z).setUv(u0, v1).setColor(colour);
        consumer.addVertex(matrix, right, bottom, z).setUv(u1, v1).setColor(colour);
        consumer.addVertex(matrix, right, top, z).setUv(u1, v0).setColor(colour);
        consumer.addVertex(matrix, left, top, z).setUv(u0, v0).setColor(colour);
    }
}
