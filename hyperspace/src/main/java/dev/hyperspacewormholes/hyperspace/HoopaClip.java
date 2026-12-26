package dev.hyperspacewormholes.hyperspace;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.hyperspacewormholes.Packets;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

import java.util.HashMap;
import java.util.Map;

/** Hides the part of a Pokemon that hasn't come through Hoopa's ring yet. */
public class HoopaClip {
    private record Plane(Vec3 point, Vec3 normal, long until) {
    }

    private static final Map<Integer, Plane> planes = new HashMap<>();
    private static final long LONGEST = 20 * 60;
    private static float[] current;
    private static ClipSource source;

    public static void register() {
        Packets.onClient(HoopaSummon.Clip.TYPE, payload -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null) return;
            if (!payload.on()) {
                planes.remove(payload.entity());
                return;
            }
            Vec3 normal = new Vec3(payload.nx(), payload.ny(), payload.nz()).normalize();
            planes.put(payload.entity(), new Plane(new Vec3(payload.x(), payload.y(), payload.z()), normal,
                    mc.level.getGameTime() + LONGEST));
        });
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null) {
                planes.clear();
                return;
            }
            long now = mc.level.getGameTime();
            planes.values().removeIf(plane -> plane.until < now);
        });
    }

    public static void begin(Entity entity, Vec3 camera) {
        current = null;
        if (planes.isEmpty() || entity == null) return;
        Plane plane = planes.get(entity.getId());
        if (plane == null) return;
        current = new float[]{(float) (plane.point.x - camera.x), (float) (plane.point.y - camera.y),
                (float) (plane.point.z - camera.z), (float) plane.normal.x, (float) plane.normal.y, (float) plane.normal.z};
    }

    public static void end() {
        if (source != null) source.flush();
        source = null;
        current = null;
    }

    public static MultiBufferSource wrap(MultiBufferSource buffers) {
        if (current == null) return buffers;
        source = new ClipSource(buffers, current);
        return source;
    }

    private static class ClipSource implements MultiBufferSource {
        private final MultiBufferSource buffers;
        private final float[] plane;
        private ClipConsumer last;

        ClipSource(MultiBufferSource buffers, float[] plane) {
            this.buffers = buffers;
            this.plane = plane;
        }

        @Override
        public VertexConsumer getBuffer(RenderType type) {
            flush();
            VertexConsumer buffer = buffers.getBuffer(type);
            if (type.mode() != VertexFormat.Mode.QUADS || type.format() != DefaultVertexFormat.NEW_ENTITY) return buffer;
            last = new ClipConsumer(buffer, plane);
            return last;
        }

        void flush() {
            if (last != null) last.flush();
            last = null;
        }
    }

    static class ClipConsumer implements VertexConsumer {
        private static final int COLOR = 1, UV0 = 2, UV1 = 4, UV2 = 8, NORMAL = 16;

        private static class Vertex {
            float x, y, z, u, v, nx, ny, nz, distance;
            int color = -1, uv1, uv2, mask;

            void copy(Vertex other) {
                x = other.x;
                y = other.y;
                z = other.z;
                u = other.u;
                v = other.v;
                nx = other.nx;
                ny = other.ny;
                nz = other.nz;
                distance = other.distance;
                color = other.color;
                uv1 = other.uv1;
                uv2 = other.uv2;
                mask = other.mask;
            }
        }

        private final VertexConsumer out;
        private final float px, py, pz, nx, ny, nz;
        private final Vertex[] quad = {new Vertex(), new Vertex(), new Vertex(), new Vertex()};
        private final Vertex[] poly = new Vertex[8];
        private int count;
        private Vertex current;

        ClipConsumer(VertexConsumer out, float[] plane) {
            this.out = out;
            px = plane[0];
            py = plane[1];
            pz = plane[2];
            nx = plane[3];
            ny = plane[4];
            nz = plane[5];
            for (int i = 0; i < poly.length; i++) poly[i] = new Vertex();
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            if (count == 4) emit();
            current = quad[count++];
            current.mask = 0;
            current.color = -1;
            current.x = x;
            current.y = y;
            current.z = z;
            current.distance = (x - px) * nx + (y - py) * ny + (z - pz) * nz;
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            return setColor((a & 255) << 24 | (r & 255) << 16 | (g & 255) << 8 | (b & 255));
        }

        @Override
        public VertexConsumer setColor(int argb) {
            if (current == null) return this;
            current.color = argb;
            current.mask |= COLOR;
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            if (current == null) return this;
            current.u = u;
            current.v = v;
            current.mask |= UV0;
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            if (current == null) return this;
            current.uv1 = (u & 0xFFFF) | v << 16;
            current.mask |= UV1;
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            if (current == null) return this;
            current.uv2 = (u & 0xFFFF) | v << 16;
            current.mask |= UV2;
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            if (current == null) return this;
            current.nx = x;
            current.ny = y;
            current.nz = z;
            current.mask |= NORMAL;
            return this;
        }

        void flush() {
            if (count == 4) emit();
            for (int i = 0; i < count; i++) put(quad[i]);
            count = 0;
            current = null;
        }

        private void emit() {
            count = 0;
            current = null;
            boolean anyIn = false, anyOut = false;
            for (Vertex vertex : quad) {
                if (vertex.distance >= 0) anyIn = true;
                else anyOut = true;
            }
            if (!anyIn) return;
            if (!anyOut) {
                for (Vertex vertex : quad) put(vertex);
                return;
            }
            int corners = 0;
            for (int i = 0; i < 4; i++) {
                Vertex a = quad[i], b = quad[(i + 1) % 4];
                if (a.distance >= 0) poly[corners++].copy(a);
                if ((a.distance >= 0) != (b.distance >= 0)) lerp(poly[corners++], a, b, a.distance / (a.distance - b.distance));
            }
            if (corners < 3) return;
            put(poly[0]);
            put(poly[1]);
            put(poly[2]);
            put(poly[corners >= 4 ? 3 : 2]);
            if (corners == 5) {
                put(poly[0]);
                put(poly[3]);
                put(poly[4]);
                put(poly[4]);
            }
        }

        private static void lerp(Vertex into, Vertex a, Vertex b, float t) {
            into.copy(a.distance >= 0 ? a : b);
            into.x = a.x + (b.x - a.x) * t;
            into.y = a.y + (b.y - a.y) * t;
            into.z = a.z + (b.z - a.z) * t;
            into.u = a.u + (b.u - a.u) * t;
            into.v = a.v + (b.v - a.v) * t;
            into.color = mix(a.color, b.color, t);
            into.distance = 0;
        }

        private static int mix(int a, int b, float t) {
            int out = 0;
            for (int shift = 0; shift < 32; shift += 8) {
                int ca = a >>> shift & 255, cb = b >>> shift & 255;
                out |= Math.round(ca + (cb - ca) * t) << shift;
            }
            return out;
        }

        private void put(Vertex vertex) {
            out.addVertex(vertex.x, vertex.y, vertex.z);
            if ((vertex.mask & COLOR) != 0) out.setColor(vertex.color);
            if ((vertex.mask & UV0) != 0) out.setUv(vertex.u, vertex.v);
            if ((vertex.mask & UV1) != 0) out.setUv1(vertex.uv1 & 0xFFFF, vertex.uv1 >>> 16);
            if ((vertex.mask & UV2) != 0) out.setUv2(vertex.uv2 & 0xFFFF, vertex.uv2 >>> 16);
            if ((vertex.mask & NORMAL) != 0) out.setNormal(vertex.nx, vertex.ny, vertex.nz);
        }
    }
}
