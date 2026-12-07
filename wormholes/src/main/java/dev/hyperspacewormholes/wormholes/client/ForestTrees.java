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
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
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

/**
 * The Ultra Forest's zigzag and wall trees, drawn as a mesh from assets/hyperspace_wormholes/ultra_forest/trees.json since
 * blocks can't lean at the game's angles. Faces are kept in vertex buffers per AREA square and texture and rebuilt only
 * when their light changes; with an Iris shader pack they're sent each frame instead. Only drawn in the Ultra Forest,
 * round the zone copy nearest the camera.
 */
public final class ForestTrees {
    private static final ResourceLocation DATA = Wormholes.id("ultra_forest/trees.json");
    private static final int STRIDE = 23;
    private static final int AREA = 48;
    /** -Dhyperspace_wormholes.forest_trees=off leaves the trees out. */
    private static final boolean OFF = "off".equals(System.getProperty("hyperspace_wormholes.forest_trees"));

    /** One texture's faces in one AREA square: per face 4 x (x, y, z, u, v), then the normal; their light; the box. */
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

        void close() {
            if (buffer != null) buffer.close();
            buffer = null;
            stale = true;
        }
    }

    private static List<Square> squares;
    private static boolean loaded;
    private static int turn;
    private static double litX = Double.NaN, litZ;
    private static ClientLevel litLevel;

    private ForestTrees() {}

    public static void register(IEventBus modBus) {
        RenderStages.afterEntities(ForestTrees::render);
    }

    private static void render(RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (OFF || mc.level == null || mc.level.dimension() != Wormholes.ULTRA_FOREST) return;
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
            for (Square s : squares) relight(mc, s, copyX, copyZ);
        } else {
            relight(mc, squares.get(turn++ % squares.size()), copyX, copyZ);
        }
        float dx = (float) (copyX - cam.x), dy = (float) -cam.y, dz = (float) (copyZ - cam.z);
        Frustum frustum = event.getFrustum();
        double far = mc.options.getEffectiveRenderDistance() * 16.0 + AREA;
        List<Square> seen = new ArrayList<>();
        for (Square s : squares) {
            AABB box = s.box.move(copyX, 0, copyZ);
            double ox = Math.max(0, Math.max(box.minX - cam.x, cam.x - box.maxX));
            double oz = Math.max(0, Math.max(box.minZ - cam.z, cam.z - box.maxZ));
            if (ox * ox + oz * oz > far * far) continue;
            if (frustum != null && !frustum.isVisible(box)) continue;
            seen.add(s);
        }
        if (ShaderPacks.inUse()) {
            ShaderPacks.inCameraView(event, () -> {
                MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
                for (Square s : seen) {
                    put(buffers.getBuffer(s.type), s, dx, dy, dz);
                    buffers.endBatch(s.type);
                }
            });
            return;
        }
        Matrix4f view = new Matrix4f(event.getModelViewMatrix()).translate(dx, dy, dz);
        for (Square s : seen) {
            if (s.stale || s.buffer == null) keep(s);
        }
        // one render state per texture (squares come grouped by texture), however many squares are in view
        RenderType current = null;
        for (Square s : seen) {
            if (s.buffer == null) continue;
            if (s.type != current) {
                if (current != null) current.clearRenderState();
                current = s.type;
                current.setupRenderState();
            }
            s.buffer.bind();
            s.buffer.drawWithShader(view, event.getProjectionMatrix(), RenderSystem.getShader());
        }
        if (current != null) current.clearRenderState();
        VertexBuffer.unbind();
    }

    private static void put(VertexConsumer buffer, Square s, float dx, float dy, float dz) {
        float[] g = s.faces;
        for (int q = 0, k = 0; q < g.length; q += STRIDE, k++) {
            int lit = s.light[k];
            float nx = g[q + 20], ny = g[q + 21], nz = g[q + 22];
            for (int c = 0; c < 4; c++) {
                int at = q + c * 5;
                buffer.addVertex(g[at] + dx, g[at + 1] + dy, g[at + 2] + dz, 0xFFFFFFFF, g[at + 3], g[at + 4],
                        OverlayTexture.NO_OVERLAY, lit, nx, ny, nz);
            }
        }
    }

    /** The square's faces into its vertex buffer, in the zone copy's own coordinates (the view matrix moves them). */
    private static void keep(Square s) {
        try (ByteBufferBuilder bytes = new ByteBufferBuilder(s.faces.length / STRIDE * 4 * s.type.format().getVertexSize() + 256)) {
            BufferBuilder builder = new BufferBuilder(bytes, s.type.mode(), s.type.format());
            put(builder, s, 0, 0, 0);
            MeshData mesh = builder.build();
            if (mesh == null) return;
            if (s.buffer == null) s.buffer = new VertexBuffer(VertexBuffer.Usage.STATIC);
            s.buffer.bind();
            s.buffer.upload(mesh);
            VertexBuffer.unbind();
            s.stale = false;
        }
    }

    /** Each face's light: the block and sky light in the cell just off its middle, along its normal. */
    private static void relight(Minecraft mc, Square s, double copyX, double copyZ) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        float[] g = s.faces;
        for (int q = 0, k = 0; q < g.length; q += STRIDE, k++) {
            double x = 0, y = 0, z = 0;
            for (int c = 0; c < 4; c++) {
                x += g[q + c * 5];
                y += g[q + c * 5 + 1];
                z += g[q + c * 5 + 2];
            }
            pos.set(Math.floor(x / 4 + g[q + 20] * 0.3 + copyX), Math.floor(y / 4 + g[q + 21] * 0.3),
                    Math.floor(z / 4 + g[q + 22] * 0.3 + copyZ));
            int lit = LevelRenderer.getLightColor(mc.level, pos);
            if (lit != s.light[k]) {
                s.light[k] = lit;
                s.stale = true;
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
                    JsonArray v = element.getAsJsonArray();
                    float[] face = new float[STRIDE];
                    for (int k = 0; k < STRIDE; k++) face[k] = v.get(k).getAsFloat();
                    int ax = Math.floorDiv((int) Math.floor((face[0] + face[10]) / 2), AREA);
                    int az = Math.floorDiv((int) Math.floor((face[2] + face[12]) / 2), AREA);
                    byArea.computeIfAbsent(((long) ax << 32) ^ (az & 0xffffffffL), key -> new ArrayList<>()).add(face);
                }
                for (List<float[]> faces : byArea.values()) {
                    float[] all = new float[faces.size() * STRIDE];
                    double x0 = Double.MAX_VALUE, y0 = Double.MAX_VALUE, z0 = Double.MAX_VALUE;
                    double x1 = -Double.MAX_VALUE, y1 = -Double.MAX_VALUE, z1 = -Double.MAX_VALUE;
                    for (int f = 0; f < faces.size(); f++) {
                        float[] face = faces.get(f);
                        System.arraycopy(face, 0, all, f * STRIDE, STRIDE);
                        for (int c = 0; c < 4; c++) {
                            x0 = Math.min(x0, face[c * 5]);
                            y0 = Math.min(y0, face[c * 5 + 1]);
                            z0 = Math.min(z0, face[c * 5 + 2]);
                            x1 = Math.max(x1, face[c * 5]);
                            y1 = Math.max(y1, face[c * 5 + 1]);
                            z1 = Math.max(z1, face[c * 5 + 2]);
                        }
                    }
                    out.add(new Square(type, all, new AABB(x0, y0, z0, x1, y1, z1)));
                }
            }
            return out;
        } catch (IOException | RuntimeException e) {
            Wormholes.LOGGER.warn("Couldn't read the Ultra Forest's trees from {}", DATA, e);
            return null;
        }
    }
}
