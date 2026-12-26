package dev.hyperspacewormholes.wormholes.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.hyperspacewormholes.wormholes.Wormholes;
import dev.hyperspacewormholes.wormholes.ride.UltraZones;
import dev.hyperspacewormholes.wormholes.world.Zone;
import dev.hyperspacewormholes.wormholes.client.render.RenderStages;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Draws the Ultra Forest's leaning trees as meshes, because blocks can't lean. */
public final class ForestTrees {
    private static final ResourceLocation DATA = Wormholes.id("ultra_forest/trees.json");
    private static final int STRIDE = 23;
    private static final int AREA = 48;

    private static final class Square {
        final RenderType type;
        final float[] faces;
        final int[] light;
        final AABB box;
        VertexBuffer buffer;
        boolean stale = true;

        Square(RenderType type, float[] faces, AABB box) {
            this.type = type;
            this.faces = faces;
            this.light = new int[faces.length / STRIDE];
            this.box = box;
        }
    }

    private static List<Square> squares;
    private static boolean loaded;
    private static int nextToRelight;
    private static double litX = Double.NaN, litZ;
    private static ClientLevel litLevel;

    private ForestTrees() {}

    public static void register(IEventBus modBus) {
        RenderStages.afterEntities(ForestTrees::render);
    }

    private static void render(RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.level.dimension() != Wormholes.ULTRA_FOREST) return;
        if (!loaded) {
            loaded = true;
            squares = load(mc);
        }
        if (squares == null || squares.isEmpty()) return;
        Vec3 cam = event.getCamera().getPosition();
        double copyX = 0, copyZ = 0;
        Zone zone = UltraZones.of(mc.level);
        if (zone != null) {
            BlockPos home = zone.centre(), near = zone.near(cam.x, cam.z).centre();
            copyX = near.getX() - home.getX();
            copyZ = near.getZ() - home.getZ();
        }
        if (copyX != litX || copyZ != litZ || mc.level != litLevel) {
            litX = copyX;
            litZ = copyZ;
            litLevel = mc.level;
            for (Square square : squares) relight(mc, square, copyX, copyZ);
        } else {
            relight(mc, squares.get(nextToRelight++ % squares.size()), copyX, copyZ);
        }
        float dx = (float) (copyX - cam.x), dy = (float) -cam.y, dz = (float) (copyZ - cam.z);
        Frustum frustum = event.getFrustum();
        double range = mc.options.getEffectiveRenderDistance() * 16.0 + AREA;
        List<Square> visible = new ArrayList<>();
        for (Square square : squares) {
            AABB box = square.box.move(copyX, 0, copyZ);
            double gapX = Math.max(0, Math.max(box.minX - cam.x, cam.x - box.maxX));
            double gapZ = Math.max(0, Math.max(box.minZ - cam.z, cam.z - box.maxZ));
            if (gapX * gapX + gapZ * gapZ > range * range) continue;
            if (frustum != null && !frustum.isVisible(box)) continue;
            visible.add(square);
        }
        if (ShaderPacks.inUse()) {
            ShaderPacks.inCameraView(event, () -> {
                MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
                for (Square square : visible) {
                    addFaces(buffers.getBuffer(square.type), square, dx, dy, dz);
                    buffers.endBatch(square.type);
                }
            });
            return;
        }
        Matrix4f view = new Matrix4f(event.getModelViewMatrix()).translate(dx, dy, dz);
        for (Square square : visible) {
            if (square.stale || square.buffer == null) upload(square);
        }
        RenderType current = null;
        for (Square square : visible) {
            if (square.buffer == null) continue;
            if (square.type != current) {
                if (current != null) current.clearRenderState();
                current = square.type;
                current.setupRenderState();
            }
            square.buffer.bind();
            square.buffer.drawWithShader(view, event.getProjectionMatrix(), RenderSystem.getShader());
        }
        if (current != null) current.clearRenderState();
        VertexBuffer.unbind();
    }

    private static void addFaces(VertexConsumer buffer, Square square, float dx, float dy, float dz) {
        float[] faces = square.faces;
        for (int q = 0, face = 0; q < faces.length; q += STRIDE, face++) {
            int lit = square.light[face];
            float nx = faces[q + 20], ny = faces[q + 21], nz = faces[q + 22];
            for (int c = 0; c < 4; c++) {
                int at = q + c * 5;
                buffer.addVertex(faces[at] + dx, faces[at + 1] + dy, faces[at + 2] + dz, 0xFFFFFFFF, faces[at + 3], faces[at + 4],
                        OverlayTexture.NO_OVERLAY, lit, nx, ny, nz);
            }
        }
    }

    private static void upload(Square square) {
        int size = square.faces.length / STRIDE * 4 * square.type.format().getVertexSize() + 256;
        try (ByteBufferBuilder bytes = new ByteBufferBuilder(size)) {
            BufferBuilder builder = new BufferBuilder(bytes, square.type.mode(), square.type.format());
            addFaces(builder, square, 0, 0, 0);
            MeshData mesh = builder.build();
            if (mesh == null) return;
            if (square.buffer == null) square.buffer = new VertexBuffer(VertexBuffer.Usage.STATIC);
            square.buffer.bind();
            square.buffer.upload(mesh);
            VertexBuffer.unbind();
            square.stale = false;
        }
    }

    private static void relight(Minecraft mc, Square square, double copyX, double copyZ) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        float[] faces = square.faces;
        for (int q = 0, face = 0; q < faces.length; q += STRIDE, face++) {
            double x = 0, y = 0, z = 0;
            for (int c = 0; c < 4; c++) {
                x += faces[q + c * 5];
                y += faces[q + c * 5 + 1];
                z += faces[q + c * 5 + 2];
            }
            pos.set(Math.floor(x / 4 + faces[q + 20] * 0.3 + copyX), Math.floor(y / 4 + faces[q + 21] * 0.3),
                    Math.floor(z / 4 + faces[q + 22] * 0.3 + copyZ));
            int lit = LevelRenderer.getLightColor(mc.level, pos);
            if (lit != square.light[face]) {
                square.light[face] = lit;
                square.stale = true;
            }
        }
    }

    private static List<Square> load(Minecraft mc) {
        try (Reader reader = mc.getResourceManager().openAsReader(DATA)) {
            JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
            JsonArray textures = json.getAsJsonArray("textures");
            JsonArray lists = json.getAsJsonArray("groups");
            List<Square> out = new ArrayList<>();
            for (int i = 0; i < textures.size(); i++) {
                RenderType type = RenderType.entityCutoutNoCull(ResourceLocation.parse(textures.get(i).getAsString()));
                Map<Long, List<float[]>> byArea = new HashMap<>();
                for (var element : lists.get(i).getAsJsonArray()) {
                    JsonArray values = element.getAsJsonArray();
                    float[] face = new float[STRIDE];
                    for (int k = 0; k < STRIDE; k++) face[k] = values.get(k).getAsFloat();
                    int ax = Math.floorDiv((int) Math.floor((face[0] + face[10]) / 2), AREA);
                    int az = Math.floorDiv((int) Math.floor((face[2] + face[12]) / 2), AREA);
                    byArea.computeIfAbsent(((long) ax << 32) ^ (az & 0xffffffffL), key -> new ArrayList<>()).add(face);
                }
                for (List<float[]> faces : byArea.values()) out.add(square(type, faces));
            }
            return out;
        } catch (IOException | RuntimeException e) {
            Wormholes.LOGGER.warn("Couldn't read the Ultra Forest's trees from {}", DATA, e);
            return null;
        }
    }

    private static Square square(RenderType type, List<float[]> faces) {
        float[] all = new float[faces.size() * STRIDE];
        double minX = Double.MAX_VALUE, minY = Double.MAX_VALUE, minZ = Double.MAX_VALUE;
        double maxX = -Double.MAX_VALUE, maxY = -Double.MAX_VALUE, maxZ = -Double.MAX_VALUE;
        for (int i = 0; i < faces.size(); i++) {
            float[] face = faces.get(i);
            System.arraycopy(face, 0, all, i * STRIDE, STRIDE);
            for (int c = 0; c < 4; c++) {
                minX = Math.min(minX, face[c * 5]);
                minY = Math.min(minY, face[c * 5 + 1]);
                minZ = Math.min(minZ, face[c * 5 + 2]);
                maxX = Math.max(maxX, face[c * 5]);
                maxY = Math.max(maxY, face[c * 5 + 1]);
                maxZ = Math.max(maxZ, face[c * 5 + 2]);
            }
        }
        return new Square(type, all, new AABB(minX, minY, minZ, maxX, maxY, maxZ));
    }
}
