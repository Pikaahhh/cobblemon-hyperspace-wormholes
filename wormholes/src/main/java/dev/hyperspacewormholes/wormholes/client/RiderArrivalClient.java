package dev.hyperspacewormholes.wormholes.client;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.hyperspacewormholes.wormholes.network.*;
import dev.hyperspacewormholes.wormholes.ride.*;
import java.util.*;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.*;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.*;
import net.minecraft.world.phys.*;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;

public final class RiderArrivalClient {
    private static final int HUD_TICKS = 10;
    private static final Map<Integer, RiderEmergence> ARRIVALS = new HashMap<>();
    private static @Nullable RiderEmergence watching;
    private static int hudHiddenTicks;

    public static void start(RiderEmergePayload payload) {
        Minecraft mc = Minecraft.getInstance();
        RiderEmergence previous = ARRIVALS.remove(payload.riderId());
        if (previous != null) finish(previous, false);
        RiderEmergence e = new RiderEmergence(payload, mc.player.getId());
        ARRIVALS.put(payload.riderId(), e);
        if (!e.isLocal) return;
        watching = e;
        mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
    }

    public static RideCamera.@Nullable View getCamera(float partialTick) {
        if (watching == null) return null;
        return watching.getCamera(partialTick);
    }

    public static boolean isWatching() {
        return watching != null;
    }

    public static float getHudHidden(float partialTick) {
        return SmoothCurve.ease((hudHiddenTicks - partialTick) / HUD_TICKS);
    }

    public static void tick(Minecraft mc) {
        if (mc.isPaused()) return;
        if (hudHiddenTicks > 0) hudHiddenTicks--;
        if (mc.player == null) reset();
        if (mc.screen instanceof ReceivingLevelScreen || RideClient.isCovered()) return;
        ARRIVALS.values().removeIf(e -> {
            glide(mc, e);
            e.age++;
            if (e.age < e.emergeTicks + e.payload.settleTicks()) return false;
            finish(e, true);
            return true;
        });
    }

    private static void glide(Minecraft mc, RiderEmergence e) {
        Entity rider = mc.level.getEntity(e.payload.riderId());
        if (rider != null) {
            if (e.isLocal && mc.player.getVehicle() == null && e.age > 2) {
                mc.level.getEntitiesOfClass(PokemonEntity.class, new AABB(e.to, e.to).inflate(4))
                        .stream().findFirst().ifPresent(mount -> mc.player.startRiding(mount, true));
            }
            e.hold(rider);
            e.hold(RiderEmergence.getMount(rider));
        }
        e.payload.passengerIds().stream().map(mc.level::getEntity).filter(Objects::nonNull).forEach(e::hold);
        if (!e.isLocal) return;

        boolean caughtUp = e.isAirborne && e.getProgress(0) >= 0.93f;
        CameraType wanted = caughtUp ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_BACK;
        if (mc.options.getCameraType() != wanted) mc.options.setCameraType(wanted);
    }

    private static void finish(RiderEmergence e, boolean tellServer) {
        e.heldEntities.forEach(UltraWarpRules::release);
        e.heldEntities.clear();
        if (e != watching) return;
        watching = null;
        hudHiddenTicks = HUD_TICKS;
        Minecraft mc = Minecraft.getInstance();
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        if (mc.player == null) return;
        if (e.isAirborne) {
            RideBody.setRotation(mc.player, e.yaw, e.yaw, 0f, 0f);
            mc.player.setYHeadRot(e.yaw);
        }
        if (tellServer && mc.player.getId() == e.payload.riderId()) {
            ClientPlayNetworking.send(RiderEmergeDonePayload.INSTANCE);
        }
    }

    public static void reset() {
        ARRIVALS.values().forEach(e -> finish(e, false));
        ARRIVALS.clear();
    }

    private static @Nullable RiderEmergence getEmergence(Entity entity) {
        for (RiderEmergence e : ARRIVALS.values()) {
            if (e.heldEntities.contains(entity)) return e;
        }
        return null;
    }

    public static boolean isEmerging(Entity entity) {
        return getEmergence(entity) != null;
    }

    // True means it pushed a pose and the caller has to pop it
    public static boolean applyTransform(Entity entity, double x, double y, double z, float partialTick, PoseStack poseStack) {
        RiderEmergence e = getEmergence(entity);
        if (e == null) return false;
        Vec3 cam = entity.getPosition(partialTick).subtract(x, y, z);
        // It can also be drawn somewhere else, like in the inventory
        if (cam.distanceToSqr(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition()) > 0.25) return false;
        Entity body = RiderEmergence.getMount(entity);
        Vec3 pivot = body.getPosition(partialTick);
        float t = e.getProgress(partialTick);
        float scale = e.getScale(t);
        float yaw = e.yaw * Mth.DEG_TO_RAD;
        Vec3 pos = e.getPos(t);

        poseStack.pushPose();
        poseStack.translate(pos.x - cam.x, pos.y - cam.y, pos.z - cam.z);
        poseStack.scale(scale, scale, scale);
        poseStack.translate(0, RiderEmergence.AIM_HEIGHT, 0);
        poseStack.mulPose(new Quaternionf().rotationAxis(e.getPitch(t) * Mth.DEG_TO_RAD, Mth.cos(yaw), 0, Mth.sin(yaw)));
        poseStack.mulPose(Axis.YP.rotationDegrees(-Mth.wrapDegrees(e.yaw - getBodyYaw(body, partialTick))));
        poseStack.translate(0, -RiderEmergence.AIM_HEIGHT, 0);
        poseStack.translate(cam.x - pivot.x, cam.y - pivot.y, cam.z - pivot.z);
        return true;
    }

    private static float getBodyYaw(Entity body, float partialTick) {
        if (!(body instanceof LivingEntity living)) return body.getViewYRot(partialTick);
        return Mth.rotLerp(partialTick, living.yBodyRotO, living.yBodyRot);
    }
}
