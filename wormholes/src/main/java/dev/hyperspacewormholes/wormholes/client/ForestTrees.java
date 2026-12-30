package dev.hyperspacewormholes.wormholes.client;

import com.google.gson.Gson;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import dev.hyperspacewormholes.wormholes.Wormholes;
import dev.hyperspacewormholes.wormholes.client.render.RenderStages;
import dev.hyperspacewormholes.wormholes.ride.UltraZones;
import dev.hyperspacewormholes.wormholes.world.Zone;
import java.io.*;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;

// Blocks can't lean and these trees do
public final class ForestTrees {
    private static final ResourceLocation DATA = Wormholes.id("ultra_forest/trees.json");
    private static final int SQUARE_SIZE = 48;
    private static final int CORNER_SIZE = 5, OPPOSITE = 2 * CORNER_SIZE, NORMAL = 4 * CORNER_SIZE;
    private static List<Square> trees;
    private static int nextToRelight;
    private static BlockPos lastCopy;
    private static ClientLevel lastLevel;

    private record Trees(String[] textures, float[][][] groups) {}

    private static final class Square {
        final RenderType type;
        // 4 corners of x, y, z, u, v, then the direction it faces
        final List<float[]> faces = new ArrayList<>();
        final VertexBuffer buffer = new VertexBuffer(VertexBuffer.Usage.STATIC);
        int[] light;
        AABB box;
        boolean needsUpload = true;

        Square(RenderType type) {
            this.type = type;
        }
    }

    public static void register() {
        RenderStages.afterEntities(ForestTrees::render);
    }

    static BlockPos getNearestCopy(ClientLevel level, Vec3 cam) {
        Zone zone = UltraZones.getZone(level);
        return zone.getNearest(cam.x, cam.z).getCentre().subtract(zone.getCentre());
    }

    private static void render(RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level.dimension() != Wormholes.ULTRA_FOREST) return;
        if (trees == null) trees = load(mc);
        if (trees.isEmpty()) return;
        Vec3 cam = event.getCamera().getPosition();
        BlockPos copy = getNearestCopy(level, cam);
        updateLights(level, copy);
        Vector3f offset = new Vector3f((float) (copy.getX() - cam.x), (float) -cam.y, (float) (copy.getZ() - cam.z));

        double range = mc.options.getEffectiveRenderDistance() * 16.0 + SQUARE_SIZE;
        List<Square> visible = new ArrayList<>();
        for (Square square : trees) {
            AABB box = square.box.move(copy);
            boolean close = box.distanceToSqr(new Vec3(cam.x, box.minY, cam.z)) <= range * range;
            if (close && event.getFrustum().isVisible(box)) visible.add(square);
        }
        if (ShaderPacks.isInUse()) {
            AfterShaders.drawInCameraView(event, () -> {
                MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
                for (Square square : visible) {
                    addFaces(buffers.getBuffer(square.type), square, offset);
                    buffers.endBatch(square.type);
                }
            });
            return;
        }

        Matrix4f view = new Matrix4f(event.getModelViewMatrix()).translate(offset);
        for (Square square : visible) {
            if (square.needsUpload) upload(square);
        }
        for (int i = 0; i < visible.size(); i++) {
            Square square = visible.get(i);
            if (i == 0 || square.type != visible.get(i - 1).type) square.type.setupRenderState();
            square.buffer.bind();
            square.buffer.drawWithShader(view, event.getProjectionMatrix(), RenderSystem.getShader());
            if (i == visible.size() - 1 || square.type != visible.get(i + 1).type) square.type.clearRenderState();
        }
        VertexBuffer.unbind();
    }

    private static void updateLights(ClientLevel level, BlockPos copy) {
        if (copy.equals(lastCopy) && level == lastLevel) {
            updateLight(level, trees.get(nextToRelight % trees.size()), copy);
            nextToRelight++;
            return;
        }
        lastCopy = copy;
        lastLevel = level;
        for (Square square : trees) updateLight(level, square, copy);
    }

    private static void addFaces(VertexConsumer buffer, Square square, Vector3f offset) {
        for (int i = 0; i < square.light.length; i++) {
            float[] face = square.faces.get(i);
            for (int corner = 0; corner < NORMAL; corner += CORNER_SIZE) {
                buffer.addVertex(face[corner] + offset.x, face[corner + 1] + offset.y, face[corner + 2] + offset.z,
                        0xFFFFFFFF, face[corner + 3], face[corner + 4], OverlayTexture.NO_OVERLAY, square.light[i],
                        face[NORMAL], face[NORMAL + 1], face[NORMAL + 2]);
            }
        }
    }

    private static void upload(Square square) {
        int size = square.faces.size() * 4 * square.type.format().getVertexSize();
        try (ByteBufferBuilder bytes = new ByteBufferBuilder(size + 256)) {
            BufferBuilder builder = new BufferBuilder(bytes, square.type.mode(), square.type.format());
            addFaces(builder, square, new Vector3f());
            square.buffer.bind();
            square.buffer.upload(builder.buildOrThrow());
            VertexBuffer.unbind();
            square.needsUpload = false;
        }
    }

    private static void updateLight(ClientLevel level, Square square, BlockPos copy) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int i = 0; i < square.light.length; i++) {
            float[] face = square.faces.get(i);
            double x = 0;
            double y = 0;
            double z = 0;
            for (int corner = 0; corner < NORMAL; corner += CORNER_SIZE) {
                x += face[corner];
                y += face[corner + 1];
                z += face[corner + 2];
            }
            pos.set(x / 4 + face[NORMAL] * 0.3 + copy.getX(), y / 4 + face[NORMAL + 1] * 0.3,
                    z / 4 + face[NORMAL + 2] * 0.3 + copy.getZ());
            int light = LevelRenderer.getLightColor(level, pos);
            square.needsUpload |= light != square.light[i];
            square.light[i] = light;
        }
    }

    private static List<Square> load(Minecraft mc) {
        List<Square> all = new ArrayList<>();
        try (Reader reader = mc.getResourceManager().openAsReader(DATA)) {
            Trees trees = new Gson().fromJson(reader, Trees.class);
            for (int i = 0; i < trees.textures.length; i++) {
                RenderType type = RenderType.entityCutoutNoCull(ResourceLocation.parse(trees.textures[i]));
                Map<Long, Square> areas = new HashMap<>();
                for (float[] face : trees.groups[i]) {
                    int x = Math.floorDiv(Mth.floor((face[0] + face[OPPOSITE]) / 2), SQUARE_SIZE);
                    int z = Math.floorDiv(Mth.floor((face[2] + face[OPPOSITE + 2]) / 2), SQUARE_SIZE);
                    areas.computeIfAbsent(ChunkPos.asLong(x, z), area -> new Square(type)).faces.add(face);
                }
                all.addAll(areas.values());
            }
            for (Square square : all) {
                square.light = new int[square.faces.size()];
                square.box = square.faces.stream().map(ForestTrees::getBounds).reduce(AABB::minmax).get();
            }
            return all;
        } catch (IOException | RuntimeException e) {
            Wormholes.LOGGER.warn("Couldn't read the Ultra Forest's trees from {}", DATA, e);
            return List.of();
        }
    }

    private static AABB getBounds(float[] face) {
        return new AABB(getCorner(face, 0), getCorner(face, 2)).minmax(new AABB(getCorner(face, 1), getCorner(face, 3)));
    }

    private static Vec3 getCorner(float[] face, int corner) {
        return new Vec3(face[corner * CORNER_SIZE], face[corner * CORNER_SIZE + 1], face[corner * CORNER_SIZE + 2]);
    }
}
