package dev.hyperspacewormholes.wormholes.client;

import dev.hyperspacewormholes.wormholes.LuminescentIce;
import dev.hyperspacewormholes.wormholes.Wormholes;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/** Colours Luminescent Ice with a smooth gradient by height. */
public final class LuminescentIceModel extends BakedModelWrapper<BakedModel> {
    private static final int BANDS = 4;
    private static final float EPSILON = 1.0e-4f;
    private static final int STRIDE = 8, COLOUR = 3, UV = 4;
    private static final ModelProperty<Integer> BLOCK_Y = new ModelProperty<>();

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
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource rand, ModelData data,
                                    @Nullable RenderType renderType) {
        List<BakedQuad> quads = super.getQuads(state, side, rand, data, renderType);
        Integer blockY = data.get(BLOCK_Y);
        if (blockY == null) return quads;
        List<BakedQuad> out = new ArrayList<>();
        for (BakedQuad quad : quads) emit(out, quad, blockY);
        return out;
    }

    private static void emit(List<BakedQuad> out, BakedQuad quad, int blockY) {
        int[] vertices = quad.getVertices();
        float[][] corners = new float[4][];
        float low = Float.MAX_VALUE;
        float high = -Float.MAX_VALUE;
        for (int v = 0; v < 4; v++) {
            int o = v * STRIDE;
            corners[v] = new float[]{Float.intBitsToFloat(vertices[o]), Float.intBitsToFloat(vertices[o + 1]),
                    Float.intBitsToFloat(vertices[o + 2]), Float.intBitsToFloat(vertices[o + UV]),
                    Float.intBitsToFloat(vertices[o + UV + 1])};
            low = Math.min(low, corners[v][1]);
            high = Math.max(high, corners[v][1]);
        }
        if (high - low < EPSILON) {
            int[] copy = vertices.clone();
            for (int v = 0; v < 4; v++) copy[v * STRIDE + COLOUR] = colour(blockY + corners[v][1]);
            out.add(copy(quad, copy));
            return;
        }
        float from = low;
        while (from < high - EPSILON) {
            float to = Math.min(high, ((float) Math.floor(from * BANDS + EPSILON) + 1) / BANDS);
            int[] copy = vertices.clone();
            for (int v = 0; v < 4; v++) {
                float[] self = corners[v];
                float[] other = corners[verticalNeighbour(corners, v)];
                boolean isTop = self[1] > other[1];
                float[] bottom = isTop ? other : self;
                float[] top = isTop ? self : other;
                float y = isTop ? to : from;
                float t = (y - low) / (high - low);
                int o = v * STRIDE;
                copy[o] = Float.floatToRawIntBits(Mth.lerp(t, bottom[0], top[0]));
                copy[o + 1] = Float.floatToRawIntBits(y);
                copy[o + 2] = Float.floatToRawIntBits(Mth.lerp(t, bottom[2], top[2]));
                copy[o + UV] = Float.floatToRawIntBits(Mth.lerp(t, bottom[3], top[3]));
                copy[o + UV + 1] = Float.floatToRawIntBits(Mth.lerp(t, bottom[4], top[4]));
                copy[o + COLOUR] = colour(blockY + y);
            }
            out.add(copy(quad, copy));
            from = to;
        }
    }

    private static BakedQuad copy(BakedQuad quad, int[] vertices) {
        return new BakedQuad(vertices, -1, quad.getDirection(), quad.getSprite(), quad.isShade(), quad.hasAmbientOcclusion());
    }

    private static int colour(float y) {
        return FastColor.ABGR32.fromArgb32(LuminescentIce.colour(y));
    }

    private static int verticalNeighbour(float[][] corners, int v) {
        for (int other = 0; other < 4; other++) {
            if (other != v && Math.abs(corners[other][0] - corners[v][0]) < EPSILON
                    && Math.abs(corners[other][2] - corners[v][2]) < EPSILON
                    && Math.abs(corners[other][1] - corners[v][1]) >= EPSILON) {
                return other;
            }
        }
        return v;
    }
}
