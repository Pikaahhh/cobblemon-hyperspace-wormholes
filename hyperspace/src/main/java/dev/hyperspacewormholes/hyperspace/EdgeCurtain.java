package dev.hyperspacewormholes.hyperspace;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import java.io.*;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import org.jetbrains.annotations.Nullable;

class EdgeCurtain {
    private static final float DEPTH = 64;
    private static final float TOP = -0.02f;
    private static final float OUT = 0.06f;

    private static ShaderInstance shader;
    private static VertexBuffer mesh;
    private static @Nullable IslandOutline built;
    private static boolean isEmpty = true;

    static void register(IEventBus modBus) {
        modBus.addListener((RegisterShadersEvent event) -> {
            try {
                event.registerShader(new ShaderInstance(event.getResourceProvider(), Hyperspace.id("edge_curtain"),
                        DefaultVertexFormat.POSITION), loaded -> shader = loaded);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });
    }

    static void draw(IslandOutline outline, Vec3 cam, double ticks) {
        if (built != outline) build(outline);
        if (isEmpty || shader == null) return;
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderTexture(0, HyperspaceSky.TEXTURE);
        shader.safeGetUniform("CornerOffset").set((float) (outline.x0 - cam.x), (float) -cam.y, (float) (outline.z0 - cam.z));
        shader.safeGetUniform("SkyAngle").set(HyperspaceSky.getAngle(ticks));
        mesh.bind();
        mesh.drawWithShader(RenderSystem.getModelViewMatrix(), RenderSystem.getProjectionMatrix(), shader);
        VertexBuffer.unbind();
    }

    private static void build(IslandOutline outline) {
        built = outline;
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
        for (EdgeLine line : outline.lines) {
            for (int i = 0; i < line.getSegmentCount(); i++) {
                EdgePoint p = line.points.get(i), q = line.getNext(i);
                if (p.y() == q.y()) {
                    addPiece(buffer, p, q, outline);
                } else {
                    addPiece(buffer, p, p.getMidpoint(q, q.along(), p.y()), outline);
                    addPiece(buffer, p.getMidpoint(q, q.along(), q.y()), q, outline);
                }
            }
        }
        MeshData data = buffer.build();
        isEmpty = data == null;
        if (isEmpty) return;
        if (mesh == null) mesh = new VertexBuffer(VertexBuffer.Usage.STATIC);
        mesh.bind();
        mesh.upload(data);
        VertexBuffer.unbind();
    }

    private static void addPiece(BufferBuilder buffer, EdgePoint p, EdgePoint q, IslandOutline outline) {
        float px = p.x() - outline.x0 + p.nx() * OUT, pz = p.z() - outline.z0 + p.nz() * OUT;
        float qx = q.x() - outline.x0 + q.nx() * OUT, qz = q.z() - outline.z0 + q.nz() * OUT;
        float bottom = TOP - DEPTH;
        buffer.addVertex(px, p.y() + TOP, pz);
        buffer.addVertex(qx, q.y() + TOP, qz);
        buffer.addVertex(qx, q.y() + bottom, qz);
        buffer.addVertex(px, p.y() + bottom, pz);
    }
}
