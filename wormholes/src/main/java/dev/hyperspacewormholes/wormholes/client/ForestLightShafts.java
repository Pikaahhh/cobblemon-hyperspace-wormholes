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

/**
 * The Ultra Forest's light shafts: the beams and glows that shine in through the roof, from
 * assets/hyperspace_wormholes/ultra_forest/light_shafts.json, added onto the scene with the forest_light shader. Shafts
 * and glows turn to face the camera, and a beam fades out near the camera so you can walk through it. Only drawn in the
 * Ultra Forest, round the zone copy nearest the camera.
 */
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
    /** Per glow: x, y, z, r, g, b, ring count, then radius and alpha per ring. */
    private static float[][] glows = new float[0][];
    /** Per shaft: from x y z, to x y z, radius, r g b, alpha at the opening, at three quarters down, at the ground. */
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
            for (float[] g : glows) glow(buffer, g, g[0] + dx, g[1] + dy, g[2] + dz, left, up);
            for (float[] s : shafts) {
                shaft(buffer, s, dx, dy, dz, 1f, 1f);
                shaft(buffer, s, dx, dy, dz, 1.8f, 0.3f);
            }
            buffers.endBatch(BEAMS);
        });
    }

    /** One glow as rings round its centre in the camera's own plane, each band two triangles a side. */
    private static void glow(VertexConsumer buffer, float[] g, float x, float y, float z, Vector3f left, Vector3f up) {
        int rings = (int) g[6];
        for (int r = 0; r + 1 < rings; r++) {
            float r0 = g[7 + 2 * r], a0 = g[8 + 2 * r], r1 = g[9 + 2 * r], a1 = g[10 + 2 * r];
            for (int s = 0; s < GLOW_SIDES; s++) {
                double t0 = 2 * Math.PI * s / GLOW_SIDES, t1 = 2 * Math.PI * (s + 1) / GLOW_SIDES;
                float c0 = (float) Math.cos(t0), s0 = (float) Math.sin(t0), c1 = (float) Math.cos(t1), s1 = (float) Math.sin(t1);
                corner(buffer, g, x, y, z, left, up, r0 * c0, r0 * s0, a0);
                corner(buffer, g, x, y, z, left, up, r1 * c0, r1 * s0, a1);
                corner(buffer, g, x, y, z, left, up, r1 * c1, r1 * s1, a1);
                corner(buffer, g, x, y, z, left, up, r0 * c0, r0 * s0, a0);
                corner(buffer, g, x, y, z, left, up, r1 * c1, r1 * s1, a1);
                corner(buffer, g, x, y, z, left, up, r0 * c1, r0 * s1, a0);
            }
        }
    }

    /** One shaft as a ribbon facing the camera (at the origin here): ACROSS columns by ALONG rows, two triangles a cell. */
    private static void shaft(VertexConsumer buffer, float[] s, float dx, float dy, float dz, float width, float bright) {
        float ax = s[0] + dx, ay = s[1] + dy, az = s[2] + dz, bx = s[3] + dx, by = s[4] + dy, bz = s[5] + dz;
        Vector3f axis = new Vector3f(bx - ax, by - ay, bz - az);
        // each row faces the camera on its own, so a long shaft beside the camera doesn't show as a flat sheet
        Vector3f[] sides = new Vector3f[ALONG.length];
        for (int r = 0; r < ALONG.length; r++) {
            float t = ALONG[r];
            Vector3f toCam = new Vector3f(-(ax + (bx - ax) * t), -(ay + (by - ay) * t), -(az + (bz - az) * t));
            Vector3f side = new Vector3f(axis).cross(toCam);
            if (side.lengthSquared() < 1e-8f) return;
            sides[r] = side.normalize().mul(s[6] * width);
        }
        float[] rowAlpha = {0f, s[10], s[11], s[12]};
        for (int r = 0; r + 1 < ALONG.length; r++) {
            for (int c = 0; c + 1 < ACROSS.length; c++) {
                float[][] q = new float[4][];
                int k = 0;
                for (int[] at : new int[][]{{r, c}, {r + 1, c}, {r + 1, c + 1}, {r, c + 1}}) {
                    float t = ALONG[at[0]], u = ACROSS[at[1]];
                    Vector3f side = sides[at[0]];
                    q[k++] = new float[]{ax + (bx - ax) * t + side.x * u, ay + (by - ay) * t + side.y * u,
                            az + (bz - az) * t + side.z * u, rowAlpha[at[0]] * PROFILE[at[1]] * bright};
                }
                for (int i : new int[]{0, 1, 2, 0, 2, 3}) {
                    buffer.addVertex(q[i][0], q[i][1], q[i][2]).setColor(s[7], s[8], s[9], q[i][3]);
                }
            }
        }
    }

    private static void corner(VertexConsumer buffer, float[] g, float x, float y, float z, Vector3f left, Vector3f up,
                               float across, float high, float alpha) {
        buffer.addVertex(x + left.x() * across + up.x() * high, y + left.y() * across + up.y() * high,
                z + left.z() * across + up.z() * high).setColor(g[3], g[4], g[5], alpha);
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
            JsonArray glowList = json.has("glows") ? json.getAsJsonArray("glows") : new JsonArray();
            float[][] read = new float[glowList.size()][];
            for (int i = 0; i < read.length; i++) {
                JsonObject glow = glowList.get(i).getAsJsonObject();
                JsonArray at = glow.getAsJsonArray("at"), rgb = glow.getAsJsonArray("rgb"), rings = glow.getAsJsonArray("rings");
                float[] g = new float[7 + 2 * rings.size()];
                for (int k = 0; k < 3; k++) {
                    g[k] = at.get(k).getAsFloat();
                    g[3 + k] = rgb.get(k).getAsFloat();
                }
                g[6] = rings.size();
                for (int k = 0; k < rings.size(); k++) {
                    g[7 + 2 * k] = rings.get(k).getAsJsonArray().get(0).getAsFloat();
                    g[8 + 2 * k] = rings.get(k).getAsJsonArray().get(1).getAsFloat();
                }
                read[i] = g;
            }
            glows = read;
            JsonArray shaftList = json.has("shafts") ? json.getAsJsonArray("shafts") : new JsonArray();
            float[][] lines = new float[shaftList.size()][];
            for (int i = 0; i < lines.length; i++) {
                JsonObject o = shaftList.get(i).getAsJsonObject();
                float[] f = new float[13];
                for (int k = 0; k < 3; k++) {
                    f[k] = o.getAsJsonArray("from").get(k).getAsFloat();
                    f[3 + k] = o.getAsJsonArray("to").get(k).getAsFloat();
                    f[7 + k] = o.getAsJsonArray("rgb").get(k).getAsFloat();
                    f[10 + k] = o.getAsJsonArray("alpha").get(k).getAsFloat();
                }
                f[6] = o.get("radius").getAsFloat();
                lines[i] = f;
            }
            shafts = lines;
            return out;
        } catch (IOException | RuntimeException e) {
            Wormholes.LOGGER.warn("Couldn't read the Ultra Forest's light shafts from {}", DATA, e);
            return null;
        }
    }
}
