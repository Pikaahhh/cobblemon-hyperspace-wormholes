package dev.hyperspacewormholes.hyperspace;

import com.mojang.blaze3d.vertex.*;
import dev.hyperspacewormholes.Packets;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.*;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Vector3f;

// Hides the part of a Pokemon that hasn't come through Hoopa's ring yet. Every face gets cut where it crosses the ring
public class HoopaClip {
    private static final int MAX_TICKS = 20 * 60;
    private static final Map<Integer, Plane> planes = new HashMap<>();

    private record Plane(Vec3 point, Vec3 normal, long expiresAt) {}

    public static void register() {
        Packets.onClient(HoopaRings.PortalClipPacket.TYPE, packet -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null) return;
            if (packet.enabled()) {
                Vec3 normal = new Vec3(packet.normal()).normalize();
                planes.put(packet.entityId(), new Plane(packet.point(), normal, mc.level.getGameTime() + MAX_TICKS));
            } else {
                planes.remove(packet.entityId());
            }
        });
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> {
            ClientLevel level = Minecraft.getInstance().level;
            planes.values().removeIf(plane -> level == null || plane.expiresAt < level.getGameTime());
        });
    }

    public static MultiBufferSource wrap(Entity entity, MultiBufferSource buffers) {
        Plane plane = planes.get(entity.getId());
        if (plane == null) return buffers;
        Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        return new ClipSource(buffers, plane.point.subtract(camera).toVector3f(), plane.normal.toVector3f());
    }

    public static void finish(MultiBufferSource buffers) {
        if (buffers instanceof ClipSource source) source.finish();
    }

    private static class ClipSource implements MultiBufferSource {
        final MultiBufferSource buffers;
        final Vector3f point;
        final Vector3f normal;
        ClipConsumer lastConsumer;

        ClipSource(MultiBufferSource buffers, Vector3f point, Vector3f normal) {
            this.buffers = buffers;
            this.point = point;
            this.normal = normal;
        }

        @Override
        public VertexConsumer getBuffer(RenderType type) {
            finish();
            VertexConsumer buffer = buffers.getBuffer(type);
            if (type.mode() != VertexFormat.Mode.QUADS || type.format() != DefaultVertexFormat.NEW_ENTITY) return buffer;
            lastConsumer = new ClipConsumer(buffer, point, normal);
            return lastConsumer;
        }

        void finish() {
            if (lastConsumer != null) lastConsumer.finish();
        }
    }

    private static class Vertex {
        final float x, y, z;
        final float distance;
        float u, v;
        float nx, ny, nz;
        int colour = -1;
        int overlay;
        int light;

        Vertex(float x, float y, float z, float distance) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.distance = distance;
        }

        boolean isVisible() {
            return distance >= 0;
        }

        static Vertex cutBetween(Vertex a, Vertex b) {
            float t = a.distance / (a.distance - b.distance);
            Vertex cut = new Vertex(Mth.lerp(t, a.x, b.x), Mth.lerp(t, a.y, b.y), Mth.lerp(t, a.z, b.z), 0);
            Vertex visible = a.isVisible() ? a : b;
            cut.u = Mth.lerp(t, a.u, b.u);
            cut.v = Mth.lerp(t, a.v, b.v);
            cut.nx = visible.nx;
            cut.ny = visible.ny;
            cut.nz = visible.nz;
            cut.overlay = visible.overlay;
            cut.light = visible.light;
            cut.colour = 0;
            for (int shift = 0; shift < 32; shift += 8) {
                cut.colour |= Math.round(Mth.lerp(t, (float) (a.colour >>> shift & 255), b.colour >>> shift & 255)) << shift;
            }
            return cut;
        }
    }

    private static class ClipConsumer implements VertexConsumer {
        final VertexConsumer out;
        final Vector3f point;
        final Vector3f normal;
        final List<Vertex> quad = new ArrayList<>();
        Vertex current = new Vertex(0, 0, 0, 0);

        ClipConsumer(VertexConsumer out, Vector3f point, Vector3f normal) {
            this.out = out;
            this.point = point;
            this.normal = normal;
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            // The 4th corner still gets its colour and light after this, so a quad only goes out when the next one starts
            if (quad.size() == 4) clipQuad();
            float distance = (x - point.x) * normal.x + (y - point.y) * normal.y + (z - point.z) * normal.z;
            current = new Vertex(x, y, z, distance);
            quad.add(current);
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            current.colour = (a & 255) << 24 | (r & 255) << 16 | (g & 255) << 8 | (b & 255);
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            current.u = u;
            current.v = v;
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            current.overlay = u & 0xFFFF | v << 16;
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            current.light = u & 0xFFFF | v << 16;
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            current.nx = x;
            current.ny = y;
            current.nz = z;
            return this;
        }

        void finish() {
            if (quad.size() == 4) clipQuad();
            quad.forEach(this::draw);
            quad.clear();
        }

        private void clipQuad() {
            List<Vertex> corners = new ArrayList<>();
            for (int i = 0; i < 4; i++) {
                Vertex a = quad.get(i), b = quad.get((i + 1) % 4);
                if (a.isVisible()) corners.add(a);
                if (a.isVisible() != b.isVisible()) corners.add(Vertex.cutBetween(a, b));
            }
            quad.clear();
            if (corners.isEmpty()) return;

            for (int i = 0; i < 4; i++) {
                draw(corners.get(Math.min(i, corners.size() - 1)));
            }
            // Cutting a corner off leaves 5 points and that needs a second quad
            if (corners.size() != 5) return;
            for (int i : new int[]{0, 3, 4, 4}) draw(corners.get(i));
        }

        private void draw(Vertex vertex) {
            out.addVertex(vertex.x, vertex.y, vertex.z, vertex.colour, vertex.u, vertex.v, vertex.overlay, vertex.light,
                    vertex.nx, vertex.ny, vertex.nz);
        }
    }
}
