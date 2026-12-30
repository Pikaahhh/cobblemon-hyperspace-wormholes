package dev.hyperspacewormholes.wormholes.client;

import com.google.gson.Gson;
import com.mojang.blaze3d.vertex.*;
import dev.hyperspacewormholes.wormholes.Wormholes;
import dev.hyperspacewormholes.wormholes.client.render.RenderStages;
import java.io.*;
import java.util.Objects;
import net.minecraft.client.*;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.*;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Vector3f;

public final class ForestLightShafts {
    private static final ResourceLocation DATA = Wormholes.id("ultra_forest/light_shafts.json");
    private static final int GLOW_SIDES = 20;
    private static final float[] BEAM_COLUMNS = {-1f, -0.55f, 0f, 0.55f, 1f};
    private static final float[] COLUMN_BRIGHTNESS = {0f, 0.6f, 1f, 0.6f, 0f};
    private static final float[] BEAM_ROWS = {0f, 0.08f, 0.75f, 1f};
    private static final float HALO_WIDTH = 1.8f;
    private static final float HALO_BRIGHTNESS = 0.3f;
    private static final int[][] CORNERS = {{0, 0}, {1, 0}, {1, 1}, {0, 0}, {1, 1}, {0, 1}};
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
    private static Light light;

    // Each ring is a radius and its alpha
    private record Glow(float[] at, float[] rgb, float[][] rings) {}

    private record Shaft(float[] from, float[] to, float radius, float[] rgb, float[] alpha) {}

    private record Light(Glow[] glows, Shaft[] shafts) {}

    public static void register(IEventBus modBus) {
        WormholesClient.registerShader(modBus, "forest_light", DefaultVertexFormat.POSITION_COLOR, loaded -> shader = loaded);
        RenderStages.afterTranslucent(event -> {
            if (!ShaderPacks.isInUse()) render(event);
        });
        AfterShaders.register(ForestLightShafts::render);
    }

    private static void render(RenderLevelStageEvent event) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level.dimension() != Wormholes.ULTRA_FOREST) return;
        if (light == null) light = loadLight();
        Vec3 cam = event.getCamera().getPosition();
        BlockPos copy = ForestTrees.getNearestCopy(level, cam);
        Vector3f offset = new Vector3f((float) (copy.getX() - cam.x), (float) -cam.y, (float) (copy.getZ() - cam.z));
        AfterShaders.drawInCameraView(event, () -> {
            MultiBufferSource.BufferSource buffers = AfterShaders.getBuffers();
            VertexConsumer buffer = buffers.getBuffer(BEAMS);
            for (Glow glow : light.glows) drawGlow(buffer, glow, offset, event.getCamera());
            for (Shaft shaft : light.shafts) {
                drawShaft(buffer, shaft, offset, 1f, 1f);
                drawShaft(buffer, shaft, offset, HALO_WIDTH, HALO_BRIGHTNESS);
            }
            buffers.endBatch(BEAMS);
        });
    }

    private static void drawGlow(VertexConsumer buffer, Glow glow, Vector3f offset, Camera camera) {
        Vector3f left = camera.getLeftVector();
        Vector3f up = camera.getUpVector();
        Vector3f centre = new Vector3f(glow.at).add(offset);
        for (int r = 0; r + 1 < glow.rings.length; r++) {
            for (int s = 0; s < GLOW_SIDES; s++) {
                for (int[] corner : CORNERS) {
                    float[] ring = glow.rings[r + corner[0]];
                    double angle = 2 * Math.PI * (s + corner[1]) / GLOW_SIDES;
                    float across = ring[0] * (float) Math.cos(angle);
                    float high = ring[0] * (float) Math.sin(angle);
                    addVertex(buffer, centre, left, across, up, high, glow.rgb, ring[1]);
                }
            }
        }
    }

    // It's flat and turns around its own length to face the camera
    private static void drawShaft(VertexConsumer buffer, Shaft shaft, Vector3f offset, float width, float brightness) {
        Vector3f from = new Vector3f(shaft.from).add(offset);
        Vector3f axis = new Vector3f(shaft.to).add(offset).sub(from);
        Vector3f[] sides = new Vector3f[BEAM_ROWS.length];
        for (int r = 0; r < BEAM_ROWS.length; r++) {
            Vector3f toCamera = new Vector3f(axis).mul(BEAM_ROWS[r]).add(from).negate();
            sides[r] = new Vector3f(axis).cross(toCamera);
            if (sides[r].lengthSquared() < 1e-8f) return;
            sides[r].normalize().mul(shaft.radius * width);
        }

        for (int r = 0; r + 1 < BEAM_ROWS.length; r++) {
            for (int c = 0; c + 1 < BEAM_COLUMNS.length; c++) {
                for (int[] corner : CORNERS) {
                    int row = r + corner[0];
                    int column = c + corner[1];
                    float alpha = row == 0 ? 0 : shaft.alpha[row - 1] * COLUMN_BRIGHTNESS[column] * brightness;
                    addVertex(buffer, from, axis, BEAM_ROWS[row], sides[row], BEAM_COLUMNS[column], shaft.rgb, alpha);
                }
            }
        }
    }

    private static void addVertex(VertexConsumer buffer, Vector3f origin, Vector3f a, float alongA, Vector3f b, float alongB,
                                  float[] rgb, float alpha) {
        buffer.addVertex(
                origin.x + a.x * alongA + b.x * alongB,
                origin.y + a.y * alongA + b.y * alongB,
                origin.z + a.z * alongA + b.z * alongB)
                .setColor(rgb[0], rgb[1], rgb[2], alpha);
    }

    private static Light loadLight() {
        try (Reader reader = Minecraft.getInstance().getResourceManager().openAsReader(DATA)) {
            Light light = new Gson().fromJson(reader, Light.class);
            Glow[] glows = Objects.requireNonNullElse(light.glows, new Glow[0]);
            Shaft[] shafts = Objects.requireNonNullElse(light.shafts, new Shaft[0]);
            return new Light(glows, shafts);
        } catch (IOException | RuntimeException e) {
            Wormholes.LOGGER.warn("Couldn't read the Ultra Forest's light shafts from {}", DATA, e);
            return new Light(new Glow[0], new Shaft[0]);
        }
    }
}
