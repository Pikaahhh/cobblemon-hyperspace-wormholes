package dev.hyperspacewormholes.wormholes.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.*;

public record SilhouetteBuffers(MultiBufferSource inner) implements MultiBufferSource {
    @Override
    public VertexConsumer getBuffer(RenderType type) {
        return new Black(inner.getBuffer(type));
    }

    private record Black(VertexConsumer inner) implements VertexConsumer {
        // The inner buffer returns itself, which would let the next colour through
        private VertexConsumer ignoreReturn(VertexConsumer ignored) {
            return this;
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            return ignoreReturn(inner.addVertex(x, y, z));
        }

        @Override
        public VertexConsumer setColor(int red, int green, int blue, int alpha) {
            return ignoreReturn(inner.setColor(0, 0, 0, alpha));
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            return ignoreReturn(inner.setUv(u, v));
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            return ignoreReturn(inner.setUv1(u, v));
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            return ignoreReturn(inner.setUv2(u, v));
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            return ignoreReturn(inner.setNormal(x, y, z));
        }
    }
}
