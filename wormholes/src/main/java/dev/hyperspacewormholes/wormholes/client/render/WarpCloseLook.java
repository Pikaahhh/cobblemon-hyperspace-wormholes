package dev.hyperspacewormholes.wormholes.client.render;

import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.hyperspacewormholes.wormholes.client.SmoothCurve;
import dev.hyperspacewormholes.wormholes.client.render.ClosingCurves.Part;
import dev.hyperspacewormholes.wormholes.ride.*;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector2f;
import org.joml.Vector3f;

// The light a Wormhole closes with. It's a stack of flat pictures facing the camera, and ClosingCurves has their timing
public final class WarpCloseLook {
    // Near is a share of the way from the camera to the Wormhole, so the parts at the bottom go in front
    private enum Layer {
        FIRST_GLOW(0.805f),
        ARMS(0.8f),
        DASHES(0.79f),
        BALL(0.77f),
        SWIRL(0.77f),
        RAYS(0.765f),
        SHELLS(0.76f),
        LUMPS(0.76f),
        RING(0.755f),
        CORE(0.75f),
        SPIKES(0.75f),
        CORE_GLOW(0.745f),
        STAR(0.745f),
        INNER_SPIKES(0.745f),
        SPARKS(0.74f),
        WORLD_FLASH(0.74f),
        RIDE_FLASH(0.12f);

        final float near;

        Layer(float near) {
            this.near = near;
        }
    }

    private record Axes(Vector3f right, Vector3f up) {
        Axes() {
            this(new Vector3f(), new Vector3f());
        }
    }

    public static final float FRAMES_PER_TICK = 30f / 20f;
    // On a ride one unit is always the same size on screen. Out in the world it goes by how big the Wormhole is
    private static final float UNIT = 0.24f;
    private static final float LEAST_UNIT = 1.6f;
    private static final float MOST_UNIT = 12f;
    private static final float WORLD_UNIT = 0.85f;
    private static final float REACH = 4.6f;
    private static final float PIXEL = 2 * REACH / ClosingSprite.ARMS.size();
    private static final float RING_RADIUS_ON_SPRITE = 0.82f;
    private static final float LUMPS_SIZE = 1.06f;
    private static final float RING_INSIDE_SIZE = 0.93f;
    private static final float INNER_SPIKES_SIZE = 0.55f;
    private static final float WORLD_FLASH_SIZE = 3.2f;
    private static final float RIDE_FLASH_START = 0.4f;
    private static final int DASHES = 11;
    private static final float DASH_FRAMES = 11;
    private static final float DASHES_FROM = 4.2f;
    private static final float DASHES_TO = 0.9f;
    private static final float DASH_LEAN = 0.35f;
    private static final float DASH_WIDTH = 0.045f;
    private static final int SPARKS = 9;
    private static final float SPARK_SIZE = 0.035f;
    private static final float GOLDEN_ANGLE = 2.399f;

    private final VertexConsumer out;
    private final Vector3f centre = new Vector3f();
    private final Axes facing = new Axes();
    private final Axes screen = new Axes();
    private final float frame;
    private final float unit;
    private final float nearer;
    private final float strength;
    private final boolean inWorld;
    private final ClosingColours colours;
    private float screenX;
    private float screenY;
    private float halfHeight;

    private WarpCloseLook(VertexConsumer out, Matrix4f pose, float size, boolean inWorld, float frame, float strength,
                          ClosingColours colours) {
        this.out = out;
        this.frame = frame;
        this.inWorld = inWorld;
        this.colours = colours;

        pose.transformPosition(centre.zero());
        Vector3f toCamera = new Vector3f(centre).normalize(-1);
        Vector3f right = facing.right;
        Vector3f up = facing.up;
        pose.transformDirection(up.set(0, 1, 0));
        up.cross(toCamera, right);
        if (right.lengthSquared() < 1e-5f) right.set(1, 0, 0);
        toCamera.cross(right.normalize(), up);

        float distance = centre.length();
        if (inWorld) {
            unit = size;
            nearer = Math.min(1f, 1.2f * unit / Math.max(distance, 0.1f));
            this.strength = Mth.clamp((distance / unit - 0.4f) / 1.4f, 0.15f, strength);
        } else {
            unit = Mth.clamp(UNIT * distance / size, LEAST_UNIT, MOST_UNIT);
            nearer = 1f;
            this.strength = strength;
        }
    }

    public static void draw(VertexConsumer out, Matrix4f pose, Quaternionf camera, float zoom, float frame, float strength,
                            boolean sun) {
        if (frame < 0 || frame > ClosingCurves.LAST_FRAME || strength <= 0) return;
        ClosingColours colours = sun ? ClosingColours.SUN : ClosingColours.MOON;
        WarpCloseLook look = new WarpCloseLook(out, pose, zoom, false, frame, strength, colours);
        look.projectToScreen(camera, zoom);
        look.draw();
    }

    public static void drawInWorld(VertexConsumer out, Matrix4f pose, float radius, float frame, RideLegend legend,
                                   WormholeKind type, boolean rainbow, float time) {
        if (frame < 0 || frame > ClosingCurves.LAST_FRAME) return;
        ClosingColours colours = switch (legend) {
            case NONE -> ClosingColours.of(type, rainbow, time);
            case SOLGALEO -> ClosingColours.SUN;
            default -> ClosingColours.MOON;
        };
        new WarpCloseLook(out, pose, radius * WORLD_UNIT, true, frame, 1f, colours).draw();
    }

    public static float getHoleScale(float frame) {
        return ClosingCurves.HOLE.size().at(frame);
    }

    public static float getHoleLight(float frame) {
        return ClosingCurves.HOLE.light().at(frame);
    }

    private void projectToScreen(Quaternionf camera, float zoom) {
        camera.transform(screen.right.set(1, 0, 0));
        camera.transform(screen.up.set(0, 1, 0));
        halfHeight = Math.max(0.1f, centre.dot(camera.transform(new Vector3f(0, 0, -1)))) / zoom;
        screenX = centre.dot(screen.right) / halfHeight;
        screenY = centre.dot(screen.up) / halfHeight;
        float coreRadius = ClosingCurves.RIDE_CORE.size().at(WarpWhite.SWELLS_FROM) * unit / halfHeight;
        WarpWhite.aim(screenX, screenY, PIXEL * UNIT, coreRadius, colours.ball(), colours.ring());
    }

    private float at(SmoothCurve curve) {
        return curve.at(frame);
    }

    private void draw() {
        float turn = Mth.DEG_TO_RAD * (2.4f * frame + 0.045f * frame * frame);
        addPart(ClosingSprite.GLOW, Layer.FIRST_GLOW, ClosingCurves.FIRST_GLOW, 1, 0, colours.swirl());
        addPart(ClosingSprite.ARMS, Layer.ARMS, ClosingCurves.ARMS, REACH, turn, colours.arms());
        addDashes();

        addPart(ClosingSprite.STAR, Layer.STAR, ClosingCurves.STAR, 1, 0.02f * frame, Draw.WHITE);
        addBall();
        addSpikes();

        addPart(ClosingSprite.RAYS, Layer.RAYS, ClosingCurves.RAYS, 1, 0.012f * frame, colours.swirl());
        addPart(ClosingSprite.SWIRL, Layer.SWIRL, ClosingCurves.SWIRL, REACH, turn, colours.swirl());
        addRing();
        if (inWorld) addWorldCore();
        else addRideCore();
    }

    private void addDashes() {
        float light = at(ClosingCurves.DASH_LIGHT);
        if (light <= 0) return;
        for (int i = 0; i < DASHES; i++) {
            float cycle = frame / DASH_FRAMES + i * 0.618f;
            int round = Mth.floor(cycle);
            float life = cycle - round;
            float angle = (i * GOLDEN_ANGLE + round * 1.7f) % Mth.TWO_PI + 0.5f * life;
            float distance = Mth.lerp(life * (0.6f + 0.4f * life), DASHES_FROM, DASHES_TO);
            float x = Mth.cos(angle) * distance;
            float y = Mth.sin(angle) * distance;
            float length = 0.14f + 0.06f * distance;
            float alpha = 0.8f * light * SmoothCurve.ease(4 * life * (1 - life));
            addStrip(Layer.DASHES, x, y, angle + DASH_LEAN, length, DASH_WIDTH, colours.shell(), alpha);
        }
    }

    private void addBall() {
        float size = at(ClosingCurves.BALL.size());
        float light = at(ClosingCurves.BALL.light());
        addFace(ClosingSprite.RING, Layer.BALL, size / RING_RADIUS_ON_SPRITE, 0, colours.ball(), light);
        addFace(ClosingSprite.DISC, Layer.BALL, size, 0, colours.ball(), light * 0.3f);
        addPart(ClosingSprite.SHELL, Layer.SHELLS, ClosingCurves.FIRST_SHELL, 1, 0, colours.shell());
        addPart(ClosingSprite.SHELL, Layer.SHELLS, ClosingCurves.SECOND_SHELL, 1, 0, colours.shell());
    }

    private void addSpikes() {
        float size = at(ClosingCurves.SPIKES.size());
        float light = at(ClosingCurves.SPIKES.light());
        int count = ClosingSprite.SPIKES.length;
        for (int i = 0; i < count; i++) {
            ClosingSprite sprite = ClosingSprite.SPIKES[i];
            float turn = 0.03f * frame;
            float outer = light * crossFade(frame / 2.4f, i, count);
            float inner = light * crossFade(frame / 2.4f + 1.5f, i, count);
            addFace(sprite, Layer.SPIKES, size, turn + i, colours.spikes(), outer);
            addFace(sprite, Layer.INNER_SPIKES, size * INNER_SPIKES_SIZE, -turn + i, Draw.WHITE, inner);
        }
    }

    private void addRing() {
        float size = at(ClosingCurves.RING.size());
        float light = at(ClosingCurves.RING.light());
        int count = ClosingSprite.LUMPS.length;
        for (int i = 0; i < count; i++) {
            float alpha = light * at(ClosingCurves.LUMPS_LIGHT) * crossFade(frame / 4, i, count);
            float turn = 0.025f * frame + i;
            addFace(ClosingSprite.LUMPS[i], Layer.LUMPS, size * LUMPS_SIZE / RING_RADIUS_ON_SPRITE, turn, colours.ring(), alpha);
        }
        float[] colour = Draw.whiten(colours.ring(), at(ClosingCurves.RING_WHITE));
        float insideLight = light * at(ClosingCurves.RING_INSIDE_LIGHT);
        addFace(ClosingSprite.RING, Layer.RING, size / RING_RADIUS_ON_SPRITE, 0, colour, light);
        addFace(ClosingSprite.RING, Layer.RING, size * RING_INSIDE_SIZE / RING_RADIUS_ON_SPRITE, 0, colours.ball(), insideLight);
    }

    private static float crossFade(float time, int i, int count) {
        float away = time - i;
        away -= count * Math.round(away / count);
        return SmoothCurve.ease(1 - Math.abs(away));
    }

    private void addWorldCore() {
        float size = at(ClosingCurves.CORE.size());
        float light = at(ClosingCurves.CORE.light());
        addFace(ClosingSprite.DISC, Layer.CORE, size, 0, Draw.WHITE, light);
        addCoreGlow(size, light);
        addSparks();
        float flash = at(ClosingCurves.WORLD_FLASH_LIGHT);
        addFace(ClosingSprite.GLOW, Layer.WORLD_FLASH, WORLD_FLASH_SIZE, 0, colours.swirl(), flash);
    }

    private void addRideCore() {
        float size = at(ClosingCurves.RIDE_CORE.size());
        float light = 1;
        if (frame < WarpWhite.SWELLS_FROM) light = at(ClosingCurves.RIDE_CORE.light());
        addWhiteCircle(Layer.CORE, WarpWhite.toCells(size * unit / halfHeight), 0, light);
        addCoreGlow(size, light);

        float growth = at(ClosingCurves.RIDE_FLASH.size());
        float smallest = WarpWhite.toCells(RIDE_FLASH_START * unit / halfHeight);
        float radius = Mth.lerp(growth, smallest, WarpWhite.getCornerDistance());
        int rims = Math.min(2, Math.round(growth * 16));
        addWhiteCircle(Layer.RIDE_FLASH, radius, rims, at(ClosingCurves.RIDE_FLASH.light()));
    }

    private void addCoreGlow(float coreSize, float coreLight) {
        float size = coreSize * at(ClosingCurves.CORE_GLOW.size());
        float light = coreLight * at(ClosingCurves.CORE_GLOW.light());
        addFace(ClosingSprite.GLOW, Layer.CORE_GLOW, size, 0, colours.swirl(), light);
    }

    private void addSparks() {
        float light = at(ClosingCurves.SPARKS.light());
        if (light <= 0) return;
        for (int i = 0; i < SPARKS; i++) {
            float angle = i * GOLDEN_ANGLE;
            float distance = (0.12f + 0.06f * (i % 4)) * at(ClosingCurves.SPARKS.size());
            float x = Mth.cos(angle) * distance;
            float y = Mth.sin(angle) * distance - 0.02f * (frame - 42);
            float twinkle = 0.55f + 0.45f * Mth.sin(frame * 1.5f + i * 2.1f);
            addStrip(Layer.SPARKS, x, y, 0, SPARK_SIZE, SPARK_SIZE, colours.swirl(), light * twinkle);
        }
    }

    private void addWhiteCircle(Layer layer, float radius, int rims, float alpha) {
        if (alpha <= 0) return;
        float cell = WarpWhite.getCellSize() * halfHeight;
        float x = (WarpWhite.getSnappedX() - screenX) * halfHeight;
        float y = (WarpWhite.getSnappedY() - screenY) * halfHeight;
        float near = layer.near;
        ClosingSprite dot = ClosingSprite.DOT;
        WarpWhite.drawCircle((x0, y0, x1, y1, part) -> {
            float[] colour = getCirclePartColour(part);
            addVertex(screen, x + x0 * cell, y + y0 * cell, near, dot.u0(), dot.v1(), colour, alpha);
            addVertex(screen, x + x1 * cell, y + y0 * cell, near, dot.u1(), dot.v1(), colour, alpha);
            addVertex(screen, x + x1 * cell, y + y1 * cell, near, dot.u1(), dot.v0(), colour, alpha);
            addVertex(screen, x + x0 * cell, y + y1 * cell, near, dot.u0(), dot.v0(), colour, alpha);
        }, radius, rims, rims);
    }

    private float[] getCirclePartColour(int part) {
        if (part == 0) return Draw.WHITE;
        if (part == 1) return colours.ball();
        return colours.ring();
    }

    private void addPart(ClosingSprite sprite, Layer layer, Part part, float scale, float turn, float[] colour) {
        addFace(sprite, layer, scale * at(part.size()), turn, colour, at(part.light()));
    }

    private void addFace(ClosingSprite sprite, Layer layer, float half, float turn, float[] colour, float alpha) {
        if (alpha <= 0) return;
        float cos = half * unit * Mth.cos(turn);
        float sin = half * unit * Mth.sin(turn);
        addQuad(sprite, layer, 0, 0, new Vector2f(cos, sin), new Vector2f(-sin, cos), colour, alpha);
    }

    private void addStrip(Layer layer, float x, float y, float turn, float length, float width, float[] colour, float alpha) {
        float cos = Mth.cos(turn);
        float sin = Mth.sin(turn);
        float along = length * unit;
        float across = width * unit;
        addQuad(ClosingSprite.DOT, layer, x * unit, y * unit, new Vector2f(cos * along, sin * along),
                new Vector2f(-sin * across, cos * across), colour, alpha);
    }

    private void addQuad(ClosingSprite sprite, Layer layer, float x, float y, Vector2f side, Vector2f top,
                         float[] colour, float alpha) {
        float near = 1 - (1 - layer.near) * nearer;
        addVertex(facing, x - side.x - top.x, y - side.y - top.y, near, sprite.u0(), sprite.v1(), colour, alpha);
        addVertex(facing, x + side.x - top.x, y + side.y - top.y, near, sprite.u1(), sprite.v1(), colour, alpha);
        addVertex(facing, x + side.x + top.x, y + side.y + top.y, near, sprite.u1(), sprite.v0(), colour, alpha);
        addVertex(facing, x - side.x + top.x, y - side.y + top.y, near, sprite.u0(), sprite.v0(), colour, alpha);
    }

    private void addVertex(Axes axes, float x, float y, float near, float u, float v, float[] colour, float alpha) {
        float worldX = centre.x + axes.right.x * x + axes.up.x * y;
        float worldY = centre.y + axes.right.y * x + axes.up.y * y;
        float worldZ = centre.z + axes.right.z * x + axes.up.z * y;
        out.addVertex(worldX * near, worldY * near, worldZ * near)
                .setUv(u, v)
                .setColor(colour[0], colour[1], colour[2], Mth.clamp(alpha * strength, 0, 1));
    }
}
