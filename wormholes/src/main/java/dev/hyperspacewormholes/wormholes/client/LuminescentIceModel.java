package dev.hyperspacewormholes.wormholes.client;

import dev.hyperspacewormholes.wormholes.*;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.renderer.v1.RendererAccess;
import net.fabricmc.fabric.api.renderer.v1.material.RenderMaterial;
import net.fabricmc.fabric.api.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.api.renderer.v1.model.*;
import net.fabricmc.fabric.api.renderer.v1.render.RenderContext;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.*;
import net.minecraft.core.*;
import net.minecraft.util.*;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;

public final class LuminescentIceModel extends ForwardingBakedModel {
    private static final int BANDS = 4;
    private static final float EPSILON = 1.0e-4f;
    private final RenderMaterial material = RendererAccess.INSTANCE.getRenderer().materialFinder().find();

    private record Corner(float x, float y, float z, float u, float v) {}

    private LuminescentIceModel(BakedModel wrapped) {
        this.wrapped = wrapped;
    }

    public static void register() {
        ModelLoadingPlugin.register(plugin -> plugin.modifyModelAfterBake().register((model, context) -> {
            ModelResourceLocation id = context.topLevelId();
            boolean ice = model != null && id != null && !id.variant().equals("inventory")
                    && id.id().getNamespace().equals(Wormholes.MOD_ID) && id.id().getPath().startsWith("luminescent_ice");
            return ice ? new LuminescentIceModel(model) : model;
        }));
    }

    @Override
    public boolean isVanillaAdapter() {
        return false;
    }

    @Override
    public void emitBlockQuads(BlockAndTintGetter level, BlockState state, BlockPos pos, Supplier<RandomSource> random,
                               RenderContext context) {
        QuadEmitter emitter = context.getEmitter();
        for (int i = 0; i <= ModelHelper.NULL_FACE_ID; i++) {
            Direction face = ModelHelper.faceFromIndex(i);
            for (BakedQuad quad : wrapped.getQuads(state, face, random.get())) emit(emitter, quad, face, pos.getY());
        }
    }

    // A face can only blend the colours of its corners and tall ones need cutting into bands
    private void emit(QuadEmitter emitter, BakedQuad quad, Direction face, int blockY) {
        emitter.fromVanilla(quad, material, face);
        Corner[] corners = new Corner[4];
        float low = Float.MAX_VALUE;
        float high = -Float.MAX_VALUE;
        for (int i = 0; i < 4; i++) {
            corners[i] = new Corner(emitter.x(i), emitter.y(i), emitter.z(i), emitter.u(i), emitter.v(i));
            low = Math.min(low, corners[i].y);
            high = Math.max(high, corners[i].y);
        }
        if (high - low < EPSILON) {
            for (int i = 0; i < 4; i++) emitter.color(i, LuminescentIce.getColour(blockY + corners[i].y));
            emitter.colorIndex(-1).emit();
            return;
        }

        float from = low;
        while (from < high - EPSILON) {
            float to = Math.min(high, ((float) Math.floor(from * BANDS + EPSILON) + 1) / BANDS);
            emitter.fromVanilla(quad, material, face);
            for (int i = 0; i < 4; i++) {
                Corner corner = corners[i];
                Corner other = getCornerAboveOrBelow(corners, corner);
                boolean isTop = corner.y > other.y;
                Corner bottom = isTop ? other : corner;
                Corner top = isTop ? corner : other;
                float y = isTop ? to : from;
                float t = (y - low) / (high - low);
                emitter.pos(i, Mth.lerp(t, bottom.x, top.x), y, Mth.lerp(t, bottom.z, top.z));
                emitter.uv(i, Mth.lerp(t, bottom.u, top.u), Mth.lerp(t, bottom.v, top.v));
                emitter.color(i, LuminescentIce.getColour(blockY + y));
            }
            emitter.colorIndex(-1).emit();
            from = to;
        }
    }

    private static Corner getCornerAboveOrBelow(Corner[] corners, Corner corner) {
        for (Corner other : corners) {
            boolean isSameSide = Math.abs(other.x - corner.x) < EPSILON && Math.abs(other.z - corner.z) < EPSILON;
            if (isSameSide && Math.abs(other.y - corner.y) >= EPSILON) return other;
        }
        return corner;
    }
}
