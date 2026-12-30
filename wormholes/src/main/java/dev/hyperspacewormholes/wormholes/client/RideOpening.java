package dev.hyperspacewormholes.wormholes.client;

import dev.hyperspacewormholes.wormholes.ride.WarpTunnel;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

// The shot of the legendary flying into the tunnel at the start of a ride, copied from the games.
// Everything is in their own units and in frames, 30 a second. The legendary is at 0 and z goes the way it flies.
public final class RideOpening {
    public static final float FOV = 35f;
    public static final float MOUTH_RADIUS = 781.5f;
    public static final float NEAR_RADIUS = 3023.5f;
    public static final float HOLE_OPENS = 161f;
    static final float FRAMES_PER_TICK = 30f / 20f;
    private static final float SIDE_UNTIL = 69f;
    private static final float HOLD_UNTIL = 85f;
    private static final float SWING_FRAMES = 101f;
    private static final float HANDOVER_FROM = 181f;
    private static final float HANDOVER_FRAMES = 30f;
    private static final float TURN_RATE = 5f;
    private static final float FALL_BACK_RATE = 4f;
    private static final float LEGEND_DISTANCE = 6000f, LEGEND_FRAMES = 197f;
    private static final float CORRIDOR_START = -34293.8f, CORRIDOR_SPEED = 161.26f;
    private static final float MOUTH_IN_CORRIDOR = -3019.6f, NEAR_END_IN_CORRIDOR = -43511f;

    private static final Path LUNALA = new Path(
            new Shot(new Vector3f(253.007f, 142.965f, 1402.08f), new Vector3f(-90.019f, 51.626f, 1221.8f)),
            new Shot(new Vector3f(348.763f, 184.353f, 201.358f), new Vector3f(-11.414f, 88.448f, 12.064f)),
            new Shot(new Vector3f(0f, 209.163f, -4007.1f), new Vector3f(0f, 97.724f, 558.125f)));
    private static final Path SOLGALEO = new Path(
            new Shot(new Vector3f(409.228f, 104.529f, 747.54f), new Vector3f(-24.016f, 96.458f, 612.135f)),
            new Shot(new Vector3f(409.228f, 104.529f, 231.3f), new Vector3f(-24.016f, 96.458f, 95.895f)),
            new Shot(new Vector3f(0f, 249.448f, -4007.1f), new Vector3f(0f, 97.724f, 558.126f)));

    private static final ScaleKey[] TUNNEL_SCALE = {
            new ScaleKey(0, 1.9054f, -0.00794f), new ScaleKey(153, 0.5f, 0f),
            new ScaleKey(178, 0.5f, 0.00201f), new ScaleKey(184, 0.81343f, 0.12018f),
            new ScaleKey(204, 5.82474f, 0.29968f), new ScaleKey(205, 6.12299f, 0.1491f),
            new ScaleKey(206, 6.12299f, 0f),
    };

    private static final float STRETCH_FROM = 83f;
    private static final float FRAMES_PER_STRETCH = 6f;
    private static final float NEAR_END_STRETCH = 0.375f;
    private static final float[] TUNNEL_STRETCH = {
            0, 856, 4714, 11815, 22374, 36682, 55125, 78214, 106626, 141279, 183456, 233549, 288351, 345042, 401324,
            455192, 504775, 548221, 583596, 608782, 621347, 622247,
    };

    public record Shot(Vector3f camera, Vector3f lookAt) {}

    private record Path(Shot start, Shot side, Shot behind) {}

    private record ScaleKey(float frame, float scale, float changePerFrame) {}

    public static boolean isPlaying(float partialTick) {
        return RideClient.isActive() && RideClient.getTime(partialTick) < WarpTunnel.OPENING_TICKS + 1;
    }

    public static float getFrame(float partialTick) {
        return RideClient.getTime(partialTick) * FRAMES_PER_TICK;
    }

    public static float getRideBlend(float partialTick) {
        if (!isPlaying(partialTick)) return 1f;
        float x = Mth.clamp((getFrame(partialTick) - HANDOVER_FROM) / HANDOVER_FRAMES, 0f, 1f);
        float left = 1 - x;
        return 1 - left * left * left * (1 + 3 * x);
    }

    public static Shot getShot(float frame, boolean isSolgaleo) {
        Path path = isSolgaleo ? SOLGALEO : LUNALA;
        Shot side = path.side;
        if (frame < HOLD_UNTIL) {
            float x = Math.min(1f, frame / SIDE_UNTIL);
            return new Shot(moveStraight(path.start.camera, side.camera, x), moveStraight(path.start.lookAt, side.lookAt, x));
        }
        float x = (frame - HOLD_UNTIL) / SWING_FRAMES;
        return new Shot(swingAround(side.camera, path.behind.camera, x), swingAround(side.lookAt, path.behind.lookAt, x));
    }

    private static Vector3f moveStraight(Vector3f from, Vector3f to, float x) {
        return new Vector3f(Mth.lerp(x, from.x, to.x), Mth.lerp(x, from.y, to.y), Mth.lerp(x, from.z, to.z));
    }

    private static Vector3f swingAround(Vector3f from, Vector3f to, float x) {
        double fromRadius = Math.hypot(from.x, from.z);
        double toRadius = Math.hypot(to.x, to.z);
        double ux = from.x / fromRadius;
        double uz = from.z / fromRadius;
        double vx = to.x / toRadius;
        double vz = to.z / toRadius;
        double angle = Math.acos(Mth.clamp(ux * vx + uz * vz, -1, 1));
        if (uz * vx - ux * vz <= 0) angle = Math.PI * 2 - angle;
        angle *= (1 - Math.exp(-TURN_RATE * x)) / (1 - Math.exp(-TURN_RATE));
        double radius = fromRadius
                + (toRadius - fromRadius) * (Math.exp(FALL_BACK_RATE * x) - 1) / (Math.exp(FALL_BACK_RATE) - 1);
        return new Vector3f((float) ((ux * Math.cos(angle) + uz * Math.sin(angle)) * radius),
                Mth.lerp(x, from.y, to.y),
                (float) ((uz * Math.cos(angle) - ux * Math.sin(angle)) * radius));
    }

    private static float getLegendZ(float frame) {
        return -LEGEND_DISTANCE + LEGEND_DISTANCE / LEGEND_FRAMES * (frame + 1);
    }

    private static float getCorridorZ(float frame) {
        return CORRIDOR_START + CORRIDOR_SPEED * frame;
    }

    public static float getMouthZ(float frame) {
        return MOUTH_IN_CORRIDOR - getCorridorZ(frame) - getLegendZ(frame);
    }

    public static float getNearEndZ(float frame) {
        return NEAR_END_IN_CORRIDOR - getCorridorZ(frame) - NEAR_END_STRETCH * getStretch(frame) - getLegendZ(frame);
    }

    private static float getStretch(float frame) {
        int last = TUNNEL_STRETCH.length - 1;
        float x = Mth.clamp((frame - STRETCH_FROM) / FRAMES_PER_STRETCH, 0f, last);
        int i = Math.min((int) x, last - 1);
        return Mth.catmullrom(x - i, TUNNEL_STRETCH[Math.max(0, i - 1)], TUNNEL_STRETCH[i],
                TUNNEL_STRETCH[i + 1], TUNNEL_STRETCH[Math.min(last, i + 2)]);
    }

    public static float getScale(float frame) {
        if (frame <= TUNNEL_SCALE[0].frame) return TUNNEL_SCALE[0].scale;
        for (int i = 1; i < TUNNEL_SCALE.length; i++) {
            if (frame <= TUNNEL_SCALE[i].frame) return hermite(TUNNEL_SCALE[i - 1], TUNNEL_SCALE[i], frame);
        }
        return TUNNEL_SCALE[TUNNEL_SCALE.length - 1].scale;
    }

    private static float hermite(ScaleKey from, ScaleKey to, float frame) {
        float length = to.frame - from.frame;
        float s = (frame - from.frame) / length;
        float s2 = s * s;
        float s3 = s2 * s;
        return (2 * s3 - 3 * s2 + 1) * from.scale + (s3 - 2 * s2 + s) * length * from.changePerFrame
                + (3 * s2 - 2 * s3) * to.scale + (s3 - s2) * length * to.changePerFrame;
    }
}
