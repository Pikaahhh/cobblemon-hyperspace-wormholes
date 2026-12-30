package dev.hyperspacewormholes.wormholes.client;

import static dev.hyperspacewormholes.wormholes.client.SkyDome.*;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import dev.hyperspacewormholes.wormholes.Wormholes;
import java.util.*;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;

public final class UltraMegalopolisSky {
    private static final int STARS = 1500;
    private static final int BAND_STARS = 1400;
    private static final float BAND_TILT = 62f;
    private static final float BAND_SPREAD = 0.11f;
    private static final int SEGMENTS = 16;
    private static final float[] SPACE = {0.020f, 0.024f, 0.058f};
    private static final float PLANET_SIZE = 4.8f;
    private static final int[][] CORNERS = {{-1, -1}, {1, -1}, {1, 1}, {-1, 1}};
    private static final VertexBuffer STARRY_SPACE = buildSpace();
    private static final List<Planet> PLANETS = List.of(
            createPlanet("crater", 40, 26),
            createPlanet("jungle", 165, 30),
            createPlanet("desert", 245, 47),
            createPlanet("plant", 100, 58),
            createPlanet("deep_sea", 312, -12));

    private record Planet(ResourceLocation texture, VertexBuffer mesh) {}

    public static void render(WorldRenderContext context) {
        Matrix4f view = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(context.positionMatrix());
        ShaderPacks.drawOutsideSky(() -> draw(view.scale(ShaderPacks.getSkyScale())));
    }

    public static void renderFinished(WorldRenderContext context) {
        draw(new Matrix4f(context.positionMatrix()));
    }

    private static void draw(Matrix4f view) {
        begin();
        STARRY_SPACE.bind();
        STARRY_SPACE.drawWithShader(view, RenderSystem.getProjectionMatrix(), GameRenderer.getPositionColorShader());
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        for (Planet planet : PLANETS) {
            RenderSystem.setShaderTexture(0, planet.texture);
            planet.mesh.bind();
            planet.mesh.drawWithShader(view, RenderSystem.getProjectionMatrix(), GameRenderer.getPositionTexColorShader());
        }
        VertexBuffer.unbind();
        RenderSystem.disableBlend();
        end();
    }

    private static VertexBuffer upload(BufferBuilder builder) {
        VertexBuffer buffer = new VertexBuffer(VertexBuffer.Usage.STATIC);
        buffer.bind();
        buffer.upload(builder.buildOrThrow());
        VertexBuffer.unbind();
        return buffer;
    }

    private static Vector3f getCorner(Vector3f centre, Vector3f right, Vector3f up, int[] corner) {
        return new Vector3f(
                centre.x + right.x * corner[0] + up.x * corner[1],
                centre.y + right.y * corner[0] + up.y * corner[1],
                centre.z + right.z * corner[0] + up.z * corner[1]);
    }

    private static Planet createPlanet(String name, float bearing, float elevation) {
        BufferBuilder quad = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        Vector3f middle = toDirection(elevation * Mth.DEG_TO_RAD, bearing * Mth.DEG_TO_RAD);
        Vector3f right = new Vector3f(0, 1, 0).cross(middle).normalize().mul(PLANET_SIZE);
        Vector3f up = new Vector3f(middle).cross(right).normalize().mul(PLANET_SIZE);
        middle.mul(RADIUS);
        for (int[] corner : CORNERS) {
            quad.addVertex(getCorner(middle, right, up, corner)).setUv((1 + corner[0]) / 2, (1 - corner[1]) / 2)
                    .setColor(1f, 1f, 1f, 1f);
        }
        return new Planet(Wormholes.id("textures/environment/planet_" + name + ".png"), upload(quad));
    }

    private static VertexBuffer buildSpace() {
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (int ring = 0; ring < SEGMENTS; ring++) {
            float bottom = -Mth.HALF_PI + ring * Mth.PI / SEGMENTS;
            float top = -Mth.HALF_PI + (ring + 1) * Mth.PI / SEGMENTS;
            addBand(buffer, new Matrix4f(), SEGMENTS * 2, 1.2f, bottom, top, SPACE, SPACE);
        }

        Random random = new Random(10_800L);
        Vector3f bandNormal = toDirection((90 - BAND_TILT) * Mth.DEG_TO_RAD, 20 * Mth.DEG_TO_RAD);
        for (int i = 0; i < STARS; i++) {
            Vector3f middle = getRandomDirection(random);
            float size = 0.15f + random.nextFloat() * 0.1f;
            float brightness = 0.55f + random.nextFloat() * 0.45f;
            addStar(buffer, random, middle, size, brightness);
        }
        for (int i = 0; i < BAND_STARS; i++) {
            Vector3f middle = getBandDirection(random, bandNormal);
            float size = 0.10f + random.nextFloat() * 0.08f;
            float brightness = 0.30f + random.nextFloat() * 0.35f;
            addStar(buffer, random, middle, size, brightness);
        }
        return upload(buffer);
    }

    private static void addStar(VertexConsumer buffer, Random random, Vector3f middle, float size, float brightness) {
        float r = brightness;
        float g = brightness;
        float b = brightness;
        float tint = random.nextFloat();
        boolean isBlue = tint < 0.10f;
        boolean isYellow = !isBlue && tint < 0.16f;
        if (isBlue) {
            r *= 0.78f;
            g *= 0.88f;
        } else if (isYellow) {
            g *= 0.92f;
            b *= 0.72f;
        }

        Vector3f start = Math.abs(middle.y) > 0.95f ? new Vector3f(1, 0, 0) : new Vector3f(0, 1, 0);
        Vector3f u = start.cross(middle).normalize();
        Vector3f v = new Vector3f(middle).cross(u).normalize();
        float spin = random.nextFloat() * Mth.TWO_PI;
        Vector3f right = new Vector3f(u).mul(Mth.cos(spin)).add(new Vector3f(v).mul(Mth.sin(spin))).mul(size);
        Vector3f up = new Vector3f(v).mul(Mth.cos(spin)).sub(new Vector3f(u).mul(Mth.sin(spin))).mul(size);
        middle.mul(RADIUS);
        for (int[] corner : CORNERS) {
            buffer.addVertex(getCorner(middle, right, up, corner)).setColor(r, g, b, 1f);
        }
    }

    private static Vector3f getRandomDirection(Random random) {
        Vector3f dir = new Vector3f();
        // A cube would get more stars towards its corners
        while (dir.lengthSquared() > 1 || dir.lengthSquared() < 0.01f) {
            dir.set(random.nextFloat() * 2 - 1, random.nextFloat() * 2 - 1, random.nextFloat() * 2 - 1);
        }
        return dir.normalize();
    }

    private static Vector3f getBandDirection(Random random, Vector3f normal) {
        Vector3f a = new Vector3f(0, 1, 0).cross(normal).normalize();
        Vector3f b = new Vector3f(normal).cross(a).normalize();
        float angle = random.nextFloat() * Mth.TWO_PI;
        float off = (float) random.nextGaussian() * BAND_SPREAD;
        return a.mul(Mth.cos(angle)).add(b.mul(Mth.sin(angle))).add(new Vector3f(normal).mul(off)).normalize();
    }
}
