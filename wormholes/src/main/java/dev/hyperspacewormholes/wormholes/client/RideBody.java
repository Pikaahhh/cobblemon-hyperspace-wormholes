package dev.hyperspacewormholes.wormholes.client;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.hyperspacewormholes.wormholes.ride.*;
import java.util.*;
import net.minecraft.client.*;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

public final class RideBody {
    private static final float LOOK_AHEAD = 40f;
    private static final float MAX_YAW = 35f, MAX_PITCH = 25f;
    private static final float TURNING = 0.07f;
    private static final double SEAT_RANGE = 12;
    private static final double KEEP_NEAR = 8;
    private static float yaw, pitch;

    static void reset() {
        yaw = pitch = 0;
    }

    static boolean isOnLegend(LocalPlayer player, RideLegend mount) {
        return mount == RideLegend.NONE || player.getVehicle() instanceof PokemonEntity legend
                && Mounts.getLegend(legend.getPokemon()) == mount;
    }

    static void keepSeated(LocalPlayer player, RideLegend mount) {
        if (mount == RideLegend.NONE || player.getVehicle() != null) return;
        player.level().getEntitiesOfClass(PokemonEntity.class, player.getBoundingBox().inflate(SEAT_RANGE)).stream()
                .min(Comparator.comparingDouble(candidate -> candidate.distanceToSqr(player)))
                .ifPresent(nearest -> player.startRiding(nearest, true));
    }

    static void removeUnriddenPokemon(LocalPlayer player) {
        boolean seated = player.getVehicle() != null;
        player.level().getEntitiesOfClass(PokemonEntity.class, player.getBoundingBox().inflate(256)).stream()
                .filter(pokemon -> !pokemon.isVehicle() && pokemon != player.getVehicle())
                .filter(pokemon -> seated || pokemon.distanceToSqr(player) > KEEP_NEAR * KEEP_NEAR).toList()
                .forEach(ghost -> player.clientLevel.removeEntity(ghost.getId(), Entity.RemovalReason.DISCARDED));
    }

    static void faceForward(Minecraft mc, LocalPlayer player, int ticks, float velX, float velY) {
        if (mc.options.getCameraType() != CameraType.THIRD_PERSON_BACK) {
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        }
        float dx = WarpTunnel.getBendX(LOOK_AHEAD, ticks) + velX * 16f;
        float dy = WarpTunnel.getBendY(LOOK_AHEAD, ticks) + velY * 16f;
        float flat = Mth.sqrt(dx * dx + LOOK_AHEAD * LOOK_AHEAD);
        float targetYaw = Mth.clamp((float) (-Mth.atan2(dx, LOOK_AHEAD) * Mth.RAD_TO_DEG), -MAX_YAW, MAX_YAW);
        float targetPitch = Mth.clamp((float) (-Mth.atan2(dy, flat) * Mth.RAD_TO_DEG), -MAX_PITCH, MAX_PITCH);
        float prevYaw = yaw, prevPitch = pitch;
        yaw = Mth.lerp(TURNING, yaw, targetYaw);
        pitch = Mth.lerp(TURNING, pitch, targetPitch);

        setRotation(player, 0f, 0f, 0f, 0f);
        Entity vehicle = player.getVehicle();
        if (vehicle == null) return;
        setRotation(vehicle, prevYaw, yaw, prevPitch, pitch);
        vehicle.setYHeadRot(yaw);
        vehicle.setYBodyRot(yaw);
        if (vehicle instanceof LivingEntity living) living.yHeadRotO = living.yBodyRotO = prevYaw;
        vehicle.setDeltaMovement(0, 0, 0);
    }

    static void setRotation(Entity entity, float yawBefore, float yaw, float pitchBefore, float pitch) {
        entity.yRotO = yawBefore;
        entity.setYRot(yaw);
        entity.xRotO = pitchBefore;
        entity.setXRot(pitch);
    }

    static void spawnTrail(LocalPlayer player, float speed) {
        Entity body = getVehicleOrSelf(player);
        RandomSource random = player.getRandom();
        for (int i = 0; i < 2; i++) {
            player.level().addParticle(ParticleTypes.END_ROD,
                    body.getX() + random.triangle(0, body.getBbWidth()),
                    body.getY() + random.nextDouble() * body.getBbHeight(),
                    body.getZ() - body.getBbWidth() * 0.5,
                    random.triangle(0, 0.03), random.triangle(0, 0.03), -0.6 - speed * 0.3);
        }
    }

    private static Entity getVehicleOrSelf(LocalPlayer player) {
        return Objects.requireNonNullElse(player.getVehicle(), player);
    }

    public static void applyBank(Entity entity, PoseStack poseStack, float partialTick) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (!RideClient.isActive() || player == null) return;
        Entity body = getVehicleOrSelf(player);
        float size = Math.max(WarpEntryClose.getLegendScale(partialTick), 1e-4f);
        float roll = RideClient.getRoll(partialTick);
        boolean isAboard = entity == body || entity.getVehicle() == body;
        boolean shrinks = size < 1f && isAboard;
        boolean banks = Math.abs(roll) >= 0.05f && isAboard;
        if (!shrinks && !banks) return;

        // Turn everyone around the middle of the legendary or the rider slides off
        Vec3 middle = body.getPosition(partialTick).add(0, body.getBbHeight() * 0.5, 0);
        Vec3 pivot = middle.subtract(entity.getPosition(partialTick));
        float facing = yaw * Mth.DEG_TO_RAD;
        poseStack.translate(pivot.x, pivot.y, pivot.z);
        if (banks) {
            poseStack.mulPose(new Quaternionf().rotationAxis(roll * Mth.DEG_TO_RAD, -Mth.sin(facing), 0, Mth.cos(facing)));
        }
        if (shrinks) poseStack.scale(size, size, size);
        poseStack.translate(-pivot.x, -pivot.y, -pivot.z);
    }
}
