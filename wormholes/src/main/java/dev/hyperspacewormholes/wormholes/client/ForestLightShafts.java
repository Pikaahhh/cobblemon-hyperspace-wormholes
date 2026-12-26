package dev.hyperspacewormholes.wormholes.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.hyperspacewormholes.wormholes.Wormholes;
import dev.hyperspacewormholes.wormholes.ride.UltraZones;
import dev.hyperspacewormholes.wormholes.world.Zone;
import dev.hyperspacewormholes.wormholes.client.render.RenderStages;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.io.Reader;

/** Draws the beams of light and glows under the Ultra Forest's roof. */
public final class ForestLightShafts {
    private static final ResourceLocation DATA = Wormholes.id("ultra_forest/light_shafts.json");
    private static final float DUST = 108 / 255f;
    private static final int STRIDE = 7;
    private static ShaderInstance shader;
    private static final RenderType BEAMS = RenderType.create("hyperspace_wormholes_forest_light",
            DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.TRIANGLES, 1536, false, false,
            RenderType.CompositeState.builder()
                    .setShaderState(new RenderStateShard.ShaderStateShard(() -> shader))
                    .setTransparencyState(RenderStateShard.LIGHTNING_TRANSPARENCY)
                    .setCullState(RenderStateShard.NO_CULL)
                    .setDepthTestState(RenderStateShard.LEQUAL_DEPTH_TEST)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .createCompositeState(false));
    private static final int GLOW_SIDES = 20;
    private static float[] mesh;
    private static float[][] glows = new float[0][];
    private static float[][] shafts = new float[0][];
    private static final float[] ACROSS = {-1f, -0.55f, 0f, 0.55f, 1f};
    private static final float[] PROFILE = {0f, 0.6f, 1f, 0.6f, 0f};
    private static final float[] ALONG = {0f, 0.08f, 0.75f, 1f};
    private static boolean loaded;

    private ForestLightShafts() {}

    public static void register(IEventBus modBus) {
        modBus.addListener((RegisterShadersEvent event) -> {
            try {
                event.registerShader(new ShaderInstance(event.getResourceProvider(), Wormholes.id("forest_light"),
                        DefaultVertexFormat.POSITION_COLOR), instance -> shader = instance);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });
        RenderStages.afterTranslucent(event -> {
            if (!ShaderPacks.inUse()) render(event);
        });
        ShaderPacks.onFinished(ForestLightShafts::render);
    }

    private static void render(RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.level.dimension() != Wormholes.ULTRA_FOREST || shader == null) return;
        if (!loaded) {
            loaded = true;
            mesh = load(mc);
        }
        if (mesh == null) return;
        Vec3 cam = event.getCamera().getPosition();
        double copyX = 0, copyZ = 0;
        Zone zone = UltraZones.of(mc.level);
        if (zone != null) {
            BlockPos home = zone.centre(), near = zone.near(cam.x, cam.z).centre();
            copyX = near.getX() - home.getX();
            copyZ = near.getZ() - home.getZ();
        }
        float dx = (float) (copyX - cam.x), dy = (float) -cam.y, dz = (float) (copyZ - cam.z);
        ShaderPacks.inCameraView(event, () -> {
            MultiBufferSource.BufferSource buffers = ShaderPacks.buffers();
            VertexConsumer buffer = buffers.getBuffer(BEAMS);
            for (int i = 0; i < mesh.length; i += STRIDE) {
                buffer.addVertex(mesh[i] + dx, mesh[i + 1] + dy, mesh[i + 2] + dz)
                        .setColor(mesh[i + 3], mesh[i + 4], mesh[i + 5], mesh[i + 6]);
            }
            Vector3f left = event.getCamera().getLeftVector(), up = event.getCamera().getUpVector();
            for (float[] glow : glows) drawGlow(buffer, glow, glow[0] + dx, glow[1] + dy, glow[2] + dz, left, up);
            for (float[] shaft : shafts) {
                drawShaft(buffer, shaft, dx, dy, dz, 1f, 1f);
                drawShaft(buffer, shaft, dx, dy, dz, 1.8f, 0.3f);
            }
            buffers.endBatch(BEAMS);
        });
    }

    private static void drawGlow(VertexConsumer buffer, float[] glow, float x, float y, float z, Vector3f left, Vector3f up) {
        int rings = (int) glow[6];
        for (int r = 0; r + 1 < rings; r++) {
            float r0 = glow[7 + 2 * r], a0 = glow[8 + 2 * r];
            float r1 = glow[9 + 2 * r], a1 = glow[10 + 2 * r];
            for (int s = 0; s < GLOW_SIDES; s++) {
                double t0 = 2 * Math.PI * s / GLOW_SIDES, t1 = 2 * Math.PI * (s + 1) / GLOW_SIDES;
                float c0 = (float) Math.cos(t0), s0 = (float) Math.sin(t0);
                float c1 = (float) Math.cos(t1), s1 = (float) Math.sin(t1);
                glowVertex(buffer, glow, x, y, z, left, up, r0 * c0, r0 * s0, a0);
                glowVertex(buffer, glow, x, y, z, left, up, r1 * c0, r1 * s0, a1);
                glowVertex(buffer, glow, x, y, z, left, up, r1 * c1, r1 * s1, a1);
                glowVertex(buffer, glow, x, y, z, left, up, r0 * c0, r0 * s0, a0);
                glowVertex(buffer, glow, x, y, z, left, up, r1 * c1, r1 * s1, a1);
                glowVertex(buffer, glow, x, y, z, left, up, r0 * c1, r0 * s1, a0);
            }
        }
    }

    private static void drawShaft(VertexConsumer buffer, float[] shaft, float dx, float dy, float dz, float width, float bright) {
        float ax = shaft[0] + dx, ay = shaft[1] + dy, az = shaft[2] + dz;
        float bx = shaft[3] + dx, by = shaft[4] + dy, bz = shaft[5] + dz;
        Vector3f axis = new Vector3f(bx - ax, by - ay, bz - az);
        Vector3f[] sides = new Vector3f[ALONG.length];
        for (int r = 0; r < ALONG.length; r++) {
            float t = ALONG[r];
            Vector3f toCam = new Vector3f(-(ax + (bx - ax) * t), -(ay + (by - ay) * t), -(az + (bz - az) * t));
            Vector3f side = new Vector3f(axis).cross(toCam);
            if (side.lengthSquared() < 1e-8f) return;
            sides[r] = side.normalize().mul(shaft[6] * width);
        }
        float[] rowAlpha = {0f, shaft[10], shaft[11], shaft[12]};
        for (int r = 0; r + 1 < ALONG.length; r++) {
            for (int c = 0; c + 1 < ACROSS.length; c++) {
                float[][] corners = new float[4][];
                int next = 0;
                for (int[] at : new int[][]{{r, c}, {r + 1, c}, {r + 1, c + 1}, {r, c + 1}}) {
                    float t = ALONG[at[0]], u = ACROSS[at[1]];
                    Vector3f side = sides[at[0]];
                    corners[next++] = new float[]{ax + (bx - ax) * t + side.x * u, ay + (by - ay) * t + side.y * u,
                            az + (bz - az) * t + side.z * u, rowAlpha[at[0]] * PROFILE[at[1]] * bright};
                }
                for (int i : new int[]{0, 1, 2, 0, 2, 3}) {
                    buffer.addVertex(corners[i][0], corners[i][1], corners[i][2]).setColor(shaft[7], shaft[8], shaft[9], corners[i][3]);
                }
            }
        }
    }

    private static void glowVertex(VertexConsumer buffer, float[] glow, float x, float y, float z, Vector3f left, Vector3f up,
                                   float across, float high, float alpha) {
        buffer.addVertex(x + left.x() * across + up.x() * high, y + left.y() * across + up.y() * high,
                z + left.z() * across + up.z() * high).setColor(glow[3], glow[4], glow[5], alpha);
    }

    private static float[] load(Minecraft mc) {
        try (Reader reader = mc.getResourceManager().openAsReader(DATA)) {
            JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
            JsonArray texture = json.getAsJsonArray("texture_colour");
            JsonArray vertices = json.getAsJsonArray("vertices");
            JsonArray triangles = json.getAsJsonArray("triangles");
            float[] out = new float[triangles.size() * STRIDE];
            for (int i = 0; i < triangles.size(); i++) {
                JsonArray vertex = vertices.get(triangles.get(i).getAsInt()).getAsJsonArray();
                int at = i * STRIDE;
                for (int k = 0; k < 3; k++) {
                    out[at + k] = vertex.get(k).getAsFloat();
                    out[at + 3 + k] = texture.get(k).getAsFloat() / 255f * vertex.get(5 + k).getAsFloat() / 255f * DUST;
                }
                out[at + 6] = vertex.get(8).getAsFloat() / 255f;
            }
            glows = readGlows(json);
            shafts = readShafts(json);
            return out;
        } catch (IOException | RuntimeException e) {
            Wormholes.LOGGER.warn("Couldn't read the Ultra Forest's light shafts from {}", DATA, e);
            return null;
        }
    }

    private static float[][] readGlows(JsonObject json) {
        JsonArray list = json.has("glows") ? json.getAsJsonArray("glows") : new JsonArray();
        float[][] out = new float[list.size()][];
        for (int i = 0; i < out.length; i++) {
            JsonObject entry = list.get(i).getAsJsonObject();
            JsonArray at = entry.getAsJsonArray("at"), rgb = entry.getAsJsonArray("rgb"), rings = entry.getAsJsonArray("rings");
            float[] glow = new float[7 + 2 * rings.size()];
            for (int k = 0; k < 3; k++) {
                glow[k] = at.get(k).getAsFloat();
                glow[3 + k] = rgb.get(k).getAsFloat();
            }
            glow[6] = rings.size();
            for (int k = 0; k < rings.size(); k++) {
                glow[7 + 2 * k] = rings.get(k).getAsJsonArray().get(0).getAsFloat();
                glow[8 + 2 * k] = rings.get(k).getAsJsonArray().get(1).getAsFloat();
            }
            out[i] = glow;
        }
        return out;
    }

    private static float[][] readShafts(JsonObject json) {
        JsonArray list = json.has("shafts") ? json.getAsJsonArray("shafts") : new JsonArray();
        float[][] out = new float[list.size()][];
        for (int i = 0; i < out.length; i++) {
            JsonObject entry = list.get(i).getAsJsonObject();
            float[] shaft = new float[13];
            for (int k = 0; k < 3; k++) {
                shaft[k] = entry.getAsJsonArray("from").get(k).getAsFloat();
                shaft[3 + k] = entry.getAsJsonArray("to").get(k).getAsFloat();
                shaft[7 + k] = entry.getAsJsonArray("rgb").get(k).getAsFloat();
                shaft[10 + k] = entry.getAsJsonArray("alpha").get(k).getAsFloat();
            }
            shaft[6] = entry.get("radius").getAsFloat();
            out[i] = shaft;
        }
        return out;
    }
}
