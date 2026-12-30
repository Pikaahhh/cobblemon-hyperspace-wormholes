package dev.hyperspacewormholes.wormholes.client.render;

import com.mojang.blaze3d.vertex.*;
import dev.hyperspacewormholes.wormholes.client.*;
import dev.hyperspacewormholes.wormholes.ride.*;
import java.util.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

final class UltraTunnel {
    private interface WallColour {
        void set(float round, float z, float[] row, int i);
    }

    // vScale is how many blocks its texture is long, twist how much it leans over per block, and spin is turns per tick
    private record Wall(ResourceLocation texture, boolean additive, float radius, int repeat, float vScale, float scroll,
                        float twist, float spin) {}

    static final float LENGTH = 440f;
    static final float[][] CLOUDS = {{0.09f, 0.13f, 0.44f}, {0.26f, 0.26f, 0.78f}};
    private static final float Z_NEAR = -50f;
    private static final float BACKDROP_SIZE = 40;
    private static final float MOTE_SPACING = 4.5f;
    private static final float MOTES_AHEAD = 190;
    private static final float FAINTEST = 0.02f;
    private static final long INDEX_SEED = 0x9E3779B97F4A7C15L;
    private static final long SLOT_SEED = 0xD1B54A32D192ED03L;
    private static final int SIDES = 36;
    private static final int STEPS = 22;
    private static final float[] COS = Draw.buildTable(SIDES + 1, i -> Mth.cos(i * Mth.TWO_PI / SIDES));
    private static final float[] SIN = Draw.buildTable(SIDES + 1, i -> Mth.sin(i * Mth.TWO_PI / SIDES));
    private static final Wall SMOKE = new Wall(WarpTextures.TUNNEL_SMOKE, false, 56, 3, 120, 0.6f, 0.011f, 1f / 1100);
    private static final Wall CLOUD = new Wall(WarpTextures.CLOUD, false, 44, 4, 90, 0.8f, -0.005f, 1f / 480);
    private static final Wall GLOW = new Wall(WarpTextures.CLOUD, true, 40, 3, 70, 1f, 0.006f, -1f / 620);
    private static final Wall ARCS = new Wall(WarpTextures.TUNNEL_ARCS, true, 38, 4, 80, 0.9f, 0.006f, 1f / 700);
    private static final Wall STARS = new Wall(WarpTextures.STARFIELD, true, 36, 6, 50, 1.3f, 0.002f, 1f / 800);
    private static final float[] MIDDLE = {0.008f, 0.008f, 0.026f};
    private static final float[] TEAL = {0.07f, 0.38f, 0.52f};
    private static final float[] GLOW_COLOUR = {0.16f, 0.26f, 0.75f};
    private static final float[] ARC_COLOUR = {0.28f, 0.42f, 0.85f};
    private static final float[] STAR_COLOUR = {0.8f, 0.88f, 1f};
    private static final float[] MOTE = {0.35f, 0.85f, 0.95f};
    private static final float[] STREAK = {0.7f, 0.85f, 1f};
    private static final float[] STREAK_END = {0.5f, 0.7f, 1f};
    private static final Map<RideLegend, float[]> PATCHES = new EnumMap<>(Map.of(
            RideLegend.NONE, new float[]{0.42f, 0.10f, 0.40f},
            RideLegend.SOLGALEO, new float[]{0.50f, 0.16f, 0.22f},
            RideLegend.LUNALA, new float[]{0.46f, 0.08f, 0.44f},
            RideLegend.NECROZMA, new float[]{0.42f, 0.30f, 0.30f}));

    private final class Ring {
        final float[] colours = new float[(SIDES + 1) * 4];
        float x;
        float y;
        float z;
        float radius;
        float u;
        float v;

        void moveTo(Wall wall, WallColour colour, float z, float turn, float scrolled) {
            this.z = z;
            x = getX(z);
            y = getY(z);
            radius = wall.radius * getTaper(z);
            u = turn * wall.repeat + z * wall.twist;
            v = z / wall.vScale + scrolled;
            for (int side = 0; side <= SIDES; side++) {
                colour.set((side % SIDES) / (float) SIDES + turn, z, colours, side * 4);
            }
        }

        void addCorner(VertexConsumer out, Wall wall, int side) {
            int i = side * 4;
            out.addVertex(pose, x + COS[side] * radius, y + SIN[side] * radius, z)
                    .setUv(side * wall.repeat / (float) SIDES + u, v)
                    .setColor(colours[i], colours[i + 1], colours[i + 2], colours[i + 3]);
        }
    }

    private final Matrix4f pose;
    private final float time;
    private final float partialTick;
    private final float heldBack;
    private final float offX;
    private final float offY;
    private final float boost;
    private final double progress;
    private final float[] smokePatch;
    private final float[] cloudPatch;
    private final float[] glowPatch;

    private UltraTunnel(Matrix4f pose, float partialTick, float heldBack) {
        this.pose = pose;
        this.partialTick = partialTick;
        this.heldBack = heldBack;
        time = RideClient.getTime(partialTick);
        progress = RideClient.getProgress(partialTick);
        offX = RideClient.getOffX(partialTick);
        offY = RideClient.getOffY(partialTick);
        float[] patch = PATCHES.get(RideClient.getMount());
        smokePatch = new float[]{patch[0] * 1.6f, patch[1] * 1.6f, patch[2] * 1.8f};
        cloudPatch = new float[]{patch[0] * 1.3f, patch[1] * 1.3f, patch[2] * 1.4f};
        glowPatch = new float[]{patch[0] * 1.6f, patch[1] * 1.6f, patch[2] * 1.6f};
        float overCruise = RideClient.getSpeed(partialTick) - WarpTunnel.CRUISE_SPEED;
        boost = Mth.clamp(overCruise / (WarpTunnel.BOOST_SPEED - WarpTunnel.CRUISE_SPEED), 0, 1);
    }

    static void draw(Matrix4f atRide, float partialTick, float heldBack) {
        UltraTunnel tunnel = new UltraTunnel(atRide, partialTick, heldBack);
        BufferBuilder middle = TunnelRenderer.beginTextured(WarpTextures.PLAIN, false);
        Draw.addSquare(middle, atRide, tunnel.getX(LENGTH), tunnel.getY(LENGTH), LENGTH, BACKDROP_SIZE, MIDDLE, 1);
        Draw.endQuads(middle);
        tunnel.drawWalls();
        tunnel.drawMotes();
        tunnel.drawStreaks();
    }

    private float getX(float z) {
        return WarpTunnel.getBendX(z, time) - offX;
    }

    private float getY(float z) {
        return WarpTunnel.getBendY(z, time) - offY;
    }

    private float getNearFade(float z) {
        return Mth.clamp(1 + (z + heldBack) / 40f, 0f, 1f);
    }

    private static float getLight(float z) {
        return 0.05f + 0.95f * (1 - Draw.smooth(0.35f, 1f, z / LENGTH));
    }

    private static float getTaper(float z) {
        float t = Math.max(0, z / LENGTH);
        return 1 - 0.5f * t * t;
    }

    private void drawWalls() {
        drawWall(SMOKE, this::colourSmoke);
        drawWall(CLOUD, this::colourCloud);
        drawWall(GLOW, this::colourGlow);
        drawWall(ARCS, this::colourArcs);
        drawWall(STARS, this::colourStars);
    }

    private void colourSmoke(float round, float z, float[] row, int i) {
        setColour(row, i, CLOUDS[1]);
        mix(row, i, getPatchAmount(round, z, 0), smokePatch);
        shade(row, i, getLight(z), getNearFade(z));
    }

    private void colourCloud(float round, float z, float[] row, int i) {
        float amount = getPatchAmount(round, z, 1.7f);
        setColour(row, i, CLOUDS[0]);
        mix(row, i, amount, cloudPatch);
        mix(row, i, getPatchAmount(round, z, 4.4f) * (1 - amount), TEAL);
        shade(row, i, getLight(z), 0.8f * getNearFade(z));
    }

    private void colourGlow(float round, float z, float[] row, int i) {
        float amount = getPatchAmount(round, z, 1.7f);
        float pulse = boost * (0.5f + 0.5f * Mth.sin(z * 0.06f + time * 0.4f));
        float alpha = (0.2f + 0.16f * amount + 0.3f * pulse) * getNearFade(z) * getLight(z) * Draw.smooth(-10, 60, z);
        setColour(row, i, GLOW_COLOUR);
        mix(row, i, amount, glowPatch);
        shade(row, i, 1, alpha);
    }

    private void colourArcs(float round, float z, float[] row, int i) {
        setColour(row, i, ARC_COLOUR);
        shade(row, i, 1, (0.09f + 0.2f * boost) * getNearFade(z) * getLight(z) * Draw.smooth(0, 80, z));
    }

    private void colourStars(float round, float z, float[] row, int i) {
        setColour(row, i, STAR_COLOUR);
        shade(row, i, 1, 0.5f * getNearFade(z) * (1 - Draw.smooth(90, 240, z)));
    }

    private static void setColour(float[] row, int i, float[] rgb) {
        System.arraycopy(rgb, 0, row, i, 3);
    }

    private static void mix(float[] row, int i, float amount, float[] rgb) {
        for (int c = 0; c < 3; c++) row[i + c] = Mth.lerp(amount, row[i + c], rgb[c]);
    }

    private static void shade(float[] row, int i, float light, float alpha) {
        for (int c = 0; c < 3; c++) row[i + c] = Mth.clamp(row[i + c] * light, 0, 1);
        row[i + 3] = Mth.clamp(alpha, 0, 1);
    }

    private void drawWall(Wall wall, WallColour colour) {
        BufferBuilder out = TunnelRenderer.beginTextured(wall.texture, wall.additive);
        float turn = Mth.frac(time * wall.spin);
        float scrolled = Mth.frac((float) (progress * wall.scroll / wall.vScale % 1.0));
        float from = Z_NEAR - heldBack;
        Ring near = new Ring();
        Ring far = new Ring();
        far.moveTo(wall, colour, LENGTH, turn, scrolled);
        // Far end first, the closer parts blend over it
        for (int step = STEPS - 1; step >= 0; step--) {
            float z = from + (LENGTH - from) * (float) Math.pow(step / (float) STEPS, 1.5);
            near.moveTo(wall, colour, z, turn, scrolled);
            for (int side = 0; side < SIDES; side++) {
                near.addCorner(out, wall, side);
                near.addCorner(out, wall, side + 1);
                far.addCorner(out, wall, side + 1);
                far.addCorner(out, wall, side);
            }
            Ring swap = near;
            near = far;
            far = swap;
        }
        Draw.endQuads(out);
    }

    private float getPatchAmount(float round, float z, float seed) {
        // Floats get too rough for the whole distance on a long ride
        float along = (float) ((z + progress) % 100_000.0);
        float angle = round * Mth.TWO_PI;
        float waves = Mth.sin(angle + along * 0.011f + seed)
                + 0.8f * Mth.sin(2 * angle - along * 0.017f + seed * 2.3f)
                + 0.6f * Mth.sin(3 * angle + along * 0.029f + seed * 0.7f);
        return Draw.smooth(0.6f, 1.9f, waves);
    }

    private void drawMotes() {
        BufferBuilder out = TunnelRenderer.beginTextured(WarpTextures.STAR, true);
        int first = Mth.floor((progress + Z_NEAR - heldBack) / MOTE_SPACING);
        int last = Mth.floor((progress + MOTES_AHEAD) / MOTE_SPACING);
        for (int i = first; i <= last; i++) {
            long seed = Noise.mix(RideClient.getSeed() ^ i * INDEX_SEED);
            float z = (float) (i * MOTE_SPACING + roll(seed, 0) * MOTE_SPACING - progress);
            float angle = roll(seed, 1) * Mth.TWO_PI + time * 0.002f;
            float distance = 10 + 22 * Mth.sqrt(roll(seed, 2));
            float half = (0.14f + 0.18f * roll(seed, 3)) * 2.2f;
            float alpha = getNearFade(z) * (1 - Draw.smooth(90, 185, z)) * (0.45f + 0.4f * roll(seed, 4));
            if (alpha < FAINTEST) continue;
            float x = getX(z) + Mth.cos(angle) * distance;
            float y = getY(z) + Mth.sin(angle) * distance;
            Draw.addSquare(out, pose, x, y, z, half, MOTE, alpha);
        }
        Draw.endQuads(out);
    }

    private void drawStreaks() {
        BufferBuilder out = TunnelRenderer.beginTextured(WarpTextures.PLAIN, true);
        float stretch = RideClient.getSpeed(partialTick) / WarpTunnel.CRUISE_SPEED;
        float strength = 0.42f + 0.58f * boost;
        for (RideStreak streak : RideClient.getStreaks()) {
            float z0 = Mth.lerp(RideClient.getStepProgress(partialTick), streak.prevZ, streak.z);
            if (z0 > LENGTH) continue;
            float z1 = z0 + streak.length * 0.28f * stretch * (0.6f + 1.6f * boost);
            float alpha = strength * streak.brightness * Draw.smooth(-6, 18, z0) * (1 - Draw.smooth(0.3f, 0.75f, z0 / LENGTH));
            if (alpha < FAINTEST) continue;

            float cos = Mth.cos(streak.angle);
            float sin = Mth.sin(streak.angle);
            float x0 = getX(z0) + cos * streak.radius;
            float y0 = getY(z0) + sin * streak.radius;
            float x1 = getX(z1) + cos * streak.radius;
            float y1 = getY(z1) + sin * streak.radius;
            float half = streak.width * (0.42f + 0.22f * boost);
            float sideX = -sin * half;
            float sideY = cos * half;
            Draw.addVertex(out, pose, x0 - sideX, y0 - sideY, z0, 0, 0, STREAK, alpha);
            Draw.addVertex(out, pose, x0 + sideX, y0 + sideY, z0, 1, 0, STREAK, alpha);
            Draw.addVertex(out, pose, x1 + sideX, y1 + sideY, z1, 1, 1, STREAK_END, alpha * 0.35f);
            Draw.addVertex(out, pose, x1 - sideX, y1 - sideY, z1, 0, 1, STREAK_END, alpha * 0.35f);
        }
        Draw.endQuads(out);
    }

    private static float roll(long seed, int slot) {
        return (Noise.mix(seed + slot * SLOT_SEED) >>> 40) / (float) (1 << 24);
    }
}
