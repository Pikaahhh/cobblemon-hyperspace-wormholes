package dev.hyperspacewormholes.wormholes.client.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import java.util.*;
import net.minecraft.client.renderer.RenderType;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;

// Draws right now instead of when Minecraft gets to that render type
public final class OwnPass {
    private record Batch(RenderType type, BufferBuilder builder, Matrix4f modelView) {}

    private final List<ByteBufferBuilder> buffers = new ArrayList<>();
    private final List<Batch> batches = new ArrayList<>();

    public VertexConsumer begin(RenderType type, Matrix4f modelView) {
        if (batches.size() == buffers.size()) buffers.add(new ByteBufferBuilder(1 << 16));
        ByteBufferBuilder buffer = buffers.get(batches.size());
        BufferBuilder builder = new BufferBuilder(buffer, type.mode(), type.format());
        batches.add(new Batch(type, builder, modelView));
        return builder;
    }

    public void draw() {
        Matrix4fStack stack = RenderSystem.getModelViewStack();
        RenderSystem.disableDepthTest();
        stack.pushMatrix();
        for (Batch batch : batches) {
            MeshData mesh = batch.builder().build();
            if (mesh == null) continue;
            stack.set(batch.modelView());
            RenderSystem.applyModelViewMatrix();
            batch.type().draw(mesh);
        }
        stack.popMatrix();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.enableDepthTest();
        batches.clear();
    }
}
