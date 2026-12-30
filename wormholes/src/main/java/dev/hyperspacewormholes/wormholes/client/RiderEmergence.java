package dev.hyperspacewormholes.wormholes.client;

import dev.hyperspacewormholes.wormholes.network.RiderEmergePayload;
import dev.hyperspacewormholes.wormholes.ride.*;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;
import org.jetbrains.annotations.Nullable;

final class RiderEmergence {
    static final double AIM_HEIGHT = 1.5;
    private static final float START_SCALE = 0.04f, FULL_SIZE_FROM = 0.6f;
    private static final float LEVEL_OUT_FROM = 0.8f, CHASE_CLOSE_FROM = 0.55f;
    private static final float MAX_PITCH = 35f;
    private static final double CAMERA_SIDE = 9, CAMERA_UP = 2.5;
    private static final double CAMERA_AHEAD = 3, CAMERA_DRIFT = 2.5;
    private static final double WALL_GAP = 0.4;

    final RiderEmergePayload payload;
    final Vec3 to;
    private final Vec3 from;
    private final Vec3 firstControl;
    private final Vec3 secondControl;
    final float yaw;
    final int emergeTicks;
    final boolean isLocal;
    final boolean isAirborne;
    final Set<Entity> heldEntities = new LinkedHashSet<>();
    int age;
    private int cameraSide;

    RiderEmergence(RiderEmergePayload payload, int playerId) {
        this.payload = payload;
        isLocal = playerId == payload.riderId() || payload.passengerIds().contains(playerId);
        isAirborne = payload.airborne();
        emergeTicks = Math.max(1, payload.emergeTicks());
        Vec3 forward = toHorizontal(payload.landing().subtract(payload.mouth()));
        float pitch = isAirborne ? 0f : RiderArrival.EXIT_PITCH * Mth.DEG_TO_RAD;
        Vec3 axis = forward.scale(Mth.cos(pitch)).add(0, -Mth.sin(pitch), 0);
        from = payload.mouth().subtract(axis.scale(1.5));
        to = payload.landing();
        Vec3 end = to.add(0, AIM_HEIGHT, 0);
        double across = end.subtract(payload.mouth()).horizontalDistance();
        double drop = Math.max(0, from.y - end.y);
        if (isAirborne) {
            firstControl = from.lerp(end, 1 / 3.0);
            secondControl = from.lerp(end, 2 / 3.0);
        } else {
            firstControl = payload.mouth().add(axis.scale(across * 0.75));
            secondControl = end.add(0, Math.max(1.5, drop * 0.6), 0);
        }
        yaw = (float) (Mth.atan2(-forward.x, forward.z) * Mth.RAD_TO_DEG);
    }

    private static Vec3 toHorizontal(Vec3 v) {
        Vec3 horizontal = new Vec3(v.x, 0, v.z);
        if (horizontal.lengthSqr() < 1e-6) return new Vec3(0, 0, 1);
        return horizontal.normalize();
    }

    void hold(Entity entity) {
        if (heldEntities.add(entity)) UltraWarpRules.hold(entity);
    }

    static Entity getMount(Entity entity) {
        if (entity.getVehicle() != null) return entity.getVehicle();
        return entity;
    }

    float getProgress(float partialTick) {
        return Mth.clamp((age + partialTick) / emergeTicks, 0f, 1f);
    }

    float getScale(float t) {
        return Mth.lerp(SmoothCurve.ease(t / FULL_SIZE_FROM), START_SCALE, 1f);
    }

    Vec3 getPos(float t) {
        Vec3 aim = getBezierPos(from, firstControl, secondControl, to.add(0, AIM_HEIGHT, 0), SmoothCurve.ease(t));
        return aim.subtract(0, AIM_HEIGHT * getScale(t), 0);
    }

    private static Vec3 getBezierPos(Vec3 a, Vec3 b, Vec3 c, Vec3 d, float u) {
        double v = 1 - u;
        return a.scale(v * v * v).add(b.scale(3 * v * v * u)).add(c.scale(3 * v * u * u)).add(d.scale(u * u * u));
    }

    float getPitch(float t) {
        Vec3 ahead = getPos(Math.min(1f, t + 0.02f)).subtract(getPos(Math.max(0f, t - 0.02f)));
        double across = ahead.horizontalDistance();
        if (across < 1e-4 && Math.abs(ahead.y) < 1e-4) return 0f;
        float pitch = Mth.clamp((float) (Mth.atan2(-ahead.y, across) * Mth.RAD_TO_DEG), -MAX_PITCH, MAX_PITCH);
        return pitch * (1 - SmoothCurve.ease((t - LEVEL_OUT_FROM) / (1 - LEVEL_OUT_FROM)));
    }

    RideCamera.View getCamera(float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        Vec3 forward = toHorizontal(to.subtract(from));
        Entity rider = mc.level.getEntity(payload.riderId());
        float t = getProgress(partialTick);
        if (isAirborne) return getChaseCamera(mc, forward, rider, t, partialTick);
        return getSideCamera(mc, forward, rider, t);
    }

    private RideCamera.View getChaseCamera(Minecraft mc, Vec3 forward, @Nullable Entity rider, float t, float partialTick) {
        float scale = getScale(t);
        Vec3 eyeOffset = new Vec3(0, 1.6, 0);
        if (rider != null) {
            eyeOffset = mc.player.getEyePosition(partialTick).subtract(getMount(rider).getPosition(partialTick));
        }
        Vec3 eyes = getPos(t).add(eyeOffset.scale(scale));

        float close = SmoothCurve.ease((t - CHASE_CLOSE_FROM) / (1 - CHASE_CLOSE_FROM));
        double back = (1.2 + 7.0 * scale) * (1 - close);
        double up = (0.3 + 1.8 * scale) * (1 - close);
        Vec3 spot = eyes.subtract(forward.scale(back)).add(0, up, 0);
        return new RideCamera.View(spot, yaw, (float) (Mth.atan2(up, back + 6) * Mth.RAD_TO_DEG));
    }

    private RideCamera.View getSideCamera(Minecraft mc, Vec3 forward, @Nullable Entity rider, float t) {
        Vec3 middle = from.lerp(to.add(0, AIM_HEIGHT, 0), 0.5);
        if (cameraSide == 0) {
            double right = getSideSpot(mc, middle, forward, 1, 0).distanceTo(middle);
            double left = getSideSpot(mc, middle, forward, -1, 0).distanceTo(middle);
            cameraSide = right >= left ? 1 : -1;
        }

        Vec3 spot = getSideSpot(mc, middle, forward, cameraSide, SmoothCurve.ease(t));
        double height = rider != null ? getMount(rider).getBbHeight() : 1.8;
        Vec3 look = getPos(t).add(0, height * 0.5 * getScale(t), 0).lerp(middle, 0.35).subtract(spot);
        double lookYaw = Mth.atan2(-look.x, look.z) * Mth.RAD_TO_DEG;
        double lookPitch = -Mth.atan2(look.y, look.horizontalDistance()) * Mth.RAD_TO_DEG;
        return new RideCamera.View(spot, (float) lookYaw, (float) lookPitch);
    }

    private static Vec3 getSideSpot(Minecraft mc, Vec3 middle, Vec3 forward, int side, float drift) {
        Vec3 right = new Vec3(-forward.z, 0, forward.x);
        Vec3 spot = middle.add(right.scale(CAMERA_SIDE * side)).add(forward.scale(CAMERA_AHEAD + CAMERA_DRIFT * drift))
                .add(0, CAMERA_UP, 0);
        BlockHitResult hit = mc.level.clip(
                new ClipContext(middle, spot, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player));
        if (hit.getType() == HitResult.Type.MISS) return spot;
        return hit.getLocation().subtract(spot.subtract(middle).normalize().scale(WALL_GAP));
    }
}
