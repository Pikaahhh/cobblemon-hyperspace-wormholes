package dev.hyperspacewormholes.wormholes.client;

import dev.hyperspacewormholes.wormholes.*;
import java.util.*;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.*;
import net.minecraft.util.*;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.*;
import org.jetbrains.annotations.Nullable;

public final class LuminescentIceModel extends BakedModelWrapper<BakedModel> {
    private static final int BANDS = 4;
    private static final float EPSILON = 1.0e-4f;
    private static final int STRIDE = 8;
    private static final int COLOUR = 3;
    private static final int UV = 4;
    private static final ModelProperty<Integer> BLOCK_Y = new ModelProperty<>();

    private record Corner(float x, float y, float z, float u, float v) {}

    private LuminescentIceModel(BakedModel wrapped) {
        super(wrapped);
    }

    public static void register(IEventBus modBus) {
        modBus.addListener(ModelEvent.ModifyBakingResult.class, event -> event.getModels().replaceAll((id, model) -> {
            boolean ice = model != null && id != null && !id.variant().equals("inventory")
                    && id.id().getNamespace().equals(Wormholes.MOD_ID) && id.id().getPath().startsWith("luminescent_ice");
            return ice ? new LuminescentIceModel(model) : model;
        }));
    }

    @Override
    public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData modelData) {
        return super.getModelData(level, pos, state, modelData).derive().with(BLOCK_Y, pos.getY()).build();
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random, ModelData data,
                                    @Nullable RenderType renderType) {
        List<BakedQuad> quads = super.getQuads(state, side, random, data, renderType);
        Integer blockY = data.get(BLOCK_Y);
        // No height when a block is drawn outside of the world, like in a menu
        if (blockY == null) return quads;
        List<BakedQuad> out = new ArrayList<>();
        for (BakedQuad quad : quads) cutIntoBands(out, quad, blockY);
        return out;
    }

    // A face can only blend the colours of its corners and tall ones need cutting into bands
    private static void cutIntoBands(List<BakedQuad> out, BakedQuad quad, int blockY) {
        int[] vertices = quad.getVertices();
        Corner[] corners = new Corner[4];
        float low = Float.MAX_VALUE;
        float high = -Float.MAX_VALUE;
        for (int i = 0; i < 4; i++) {
            corners[i] = readCorner(vertices, i * STRIDE);
            low = Math.min(low, corners[i].y);
            high = Math.max(high, corners[i].y);
        }
        if (high - low < EPSILON) {
            int[] flat = vertices.clone();
            for (int i = 0; i < 4; i++) flat[i * STRIDE + COLOUR] = toVertexColour(blockY + corners[i].y);
            out.add(withVertices(quad, flat));
            return;
        }

        float from = low;
        while (from < high - EPSILON) {
            float to = Math.min(high, ((float) Math.floor(from * BANDS + EPSILON) + 1) / BANDS);
            int[] band = vertices.clone();
            for (int i = 0; i < 4; i++) {
                Corner corner = corners[i];
                Corner other = getCornerAboveOrBelow(corners, corner);
                boolean isTop = corner.y > other.y;
                Corner bottom = isTop ? other : corner;
                Corner top = isTop ? corner : other;
                float y = isTop ? to : from;
                float t = (y - low) / (high - low);
                int at = i * STRIDE;
                band[at] = Float.floatToRawIntBits(Mth.lerp(t, bottom.x, top.x));
                band[at + 1] = Float.floatToRawIntBits(y);
                band[at + 2] = Float.floatToRawIntBits(Mth.lerp(t, bottom.z, top.z));
                band[at + COLOUR] = toVertexColour(blockY + y);
                band[at + UV] = Float.floatToRawIntBits(Mth.lerp(t, bottom.u, top.u));
                band[at + UV + 1] = Float.floatToRawIntBits(Mth.lerp(t, bottom.v, top.v));
            }
            out.add(withVertices(quad, band));
            from = to;
        }
    }

    private static Corner readCorner(int[] vertices, int at) {
        return new Corner(Float.intBitsToFloat(vertices[at]), Float.intBitsToFloat(vertices[at + 1]),
                Float.intBitsToFloat(vertices[at + 2]), Float.intBitsToFloat(vertices[at + UV]),
                Float.intBitsToFloat(vertices[at + UV + 1]));
    }

    private static BakedQuad withVertices(BakedQuad quad, int[] vertices) {
        return new BakedQuad(vertices, -1, quad.getDirection(), quad.getSprite(), quad.isShade(), quad.hasAmbientOcclusion());
    }

    private static int toVertexColour(float y) {
        return FastColor.ABGR32.fromArgb32(LuminescentIce.getColour(y));
    }

    private static Corner getCornerAboveOrBelow(Corner[] corners, Corner corner) {
        for (Corner other : corners) {
            boolean isSameSide = Math.abs(other.x - corner.x) < EPSILON && Math.abs(other.z - corner.z) < EPSILON;
            if (isSameSide && Math.abs(other.y - corner.y) >= EPSILON) return other;
        }
        return corner;
    }
}
