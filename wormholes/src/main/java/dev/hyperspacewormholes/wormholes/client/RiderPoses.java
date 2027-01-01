package dev.hyperspacewormholes.wormholes.client;

import com.cobblemon.mod.common.api.riding.Seat;
import com.cobblemon.mod.common.client.MountedPokemonAnimationRenderController;
import com.cobblemon.mod.common.client.entity.PokemonClientDelegate;
import com.cobblemon.mod.common.client.render.MatrixWrapper;
import com.cobblemon.mod.common.client.render.models.blockbench.*;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.hyperspacewormholes.wormholes.ride.*;
import java.util.*;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector2f;
import org.joml.Vector3f;

public final class RiderPoses {
    private static final int MAX_RIDERS = 4;
    private static final double SLOWEST = 0.03, FULL_SPEED = 0.28;
    private static final float DRIFT = 50;
    private static final double FLOOR_SEARCH = 16;
    private static final float NO_FLOOR = -100;
    private static final float HANDS_OUT_SECONDS = 0.4f;
    // Cobblemon puts a rider's eyes this far over their seat
    private static final float EYES_ABOVE_SEAT = 1.27f;
    // Cobblemon draws riders this much higher than it puts their camera
    private static final float SITS_HIGHER = 0.35f;
    private static final Map<Entity, Ride> RIDES = new WeakHashMap<>();

    private record HandBone(String name, Vector3f still, Vector3f moving) {
        HandBone(String name, float x, float y, float z, float movingX, float movingY, float movingZ) {
            this(name, new Vector3f(x, y, z), new Vector3f(movingX, movingY, movingZ));
        }
    }

    // Necrozma's arms and claws with both palms up in front of it
    private static final List<HandBone> HANDS = List.of(
            new HandBone("bone48", 1.556f, 10.519f, 99.285f, 0.203f, 25.438f, 93.399f),
            new HandBone("bone93", -0.629f, 6.498f, -101.925f, -2.039f, -29.24f, -82.194f),
            new HandBone("bone52", -71.209f, 65.958f, 25.377f, -79.425f, 53.3f, 21.716f),
            new HandBone("bone100", -89.47f, -65.661f, -8.179f, -101.407f, -57.01f, -4.112f),
            new HandBone("finger_left", 2.928f, 40.6f, 16.823f, 4.015f, 43.615f, 23.811f),
            new HandBone("finger_left3", 0.694f, 31.836f, 16.48f, 1.631f, 34.857f, 23.254f),
            new HandBone("finger_left2", -1.311f, 23.068f, 16.533f, -0.452f, 26.089f, 23.149f),
            new HandBone("bone168", 2.589f, -39.599f, -18.956f, 4.449f, -44.738f, -23.582f),
            new HandBone("bone116", 0.397f, -30.834f, -18.676f, 1.999f, -35.983f, -22.935f),
            new HandBone("bone174", -1.587f, -22.066f, -18.778f, -0.12f, -27.216f, -22.767f));
    private static final List<String> LEFT_CLAWS = List.of("bone66", "bone68", "bone60", "bone62", "bone72", "bone74");
    private static final List<String> RIGHT_CLAWS = List.of("bone170", "bone172", "bone119", "bone166", "bone176", "bone178");
    private static final float CLAW_CURL = 47.5f;

    private static final class Ride {
        final RiderSwing swing = new RiderSwing();
        final Quaternionf facing = new Quaternionf();
        final float startedAt;
        float seconds;
        int floorTick = -1;
        float floor;
        List<Entity> riders = List.of();
        List<RiderBody> bodies = List.of();

        Ride(float seconds) {
            startedAt = this.seconds = seconds;
        }
    }

    public static void update(PokemonEntity mount, PosableModel model, PosableState state) {
        ChainedMount type = mount.getPassengers().isEmpty() ? null : ChainedMount.get(mount.getPokemon());
        Map<String, ModelPart> parts = model.getRelevantPartsByName();
        MatrixWrapper root = state.getLocatorStates().get("root");
        if (type == null || root == null || !parts.keySet().containsAll(type.bones)) {
            RIDES.remove(mount);
            return;
        }

        float seconds = (mount.tickCount + state.getPartialTicks()) / 20f;
        Ride ride = RIDES.computeIfAbsent(mount, entity -> new Ride(seconds));
        float elapsed = Mth.clamp(seconds - ride.seconds, 0, 0.25f);
        ride.swing.update(getSpeed(mount), elapsed);
        ride.seconds = seconds;
        if (type == ChainedMount.NECROZMA) holdOutHands(parts, ride);
        if (ride.floorTick != mount.tickCount) {
            ride.floorTick = mount.tickCount;
            ride.floor = findFloor(mount);
        }

        Quaternionf rotation = root.getMatrix().getNormalizedRotation(new Quaternionf());
        Vector3f ahead = rotation.transform(new Vector3f(0, 0, -1));
        Vector3f behindBefore = ride.facing.transform(new Vector3f(0, 0, 1));
        ride.facing.rotationY((float) Mth.atan2(-ahead.x, -ahead.z)).slerp(rotation, Mth.clamp(ride.swing.get(0), 0, 1));
        if (elapsed > 0) trailBehind(mount, ride, behindBefore, elapsed);
        Matrix4f toMount = new Matrix4f().rotation(ride.facing).invert().mul(root.getMatrix());

        Map<String, Entity> seats = getSeatedRiders(mount);
        ride.riders = List.copyOf(seats.values());
        ride.bodies = RiderChain.create(type, bone -> new Matrix4f(toMount).mul(Bones.getMatrix(model, bone)), ride.swing,
                Math.min(ride.riders.size(), MAX_RIDERS), seconds, ride.floor);
        moveSeats(state, ride, List.copyOf(seats.keySet()));
    }

    private static void trailBehind(PokemonEntity mount, Ride ride, Vector3f behindBefore, float seconds) {
        Vector3f behind = ride.facing.transformInverse(behindBefore);
        Vector2f turning = new Vector2f(behind.x, behind.y).mul(Mth.RAD_TO_DEG / seconds);
        Vector3f move = ride.facing.transformInverse(mount.position().subtract(mount.xOld, mount.yOld, mount.zOld).toVector3f());
        ride.swing.trailBehind(turning, new Vector2f(move.x, move.y).mul(DRIFT), seconds);
    }

    // The camera, name tag and hitbox all follow the seat
    private static void moveSeats(PosableState state, Ride ride, List<String> seats) {
        for (int i = 0; i < ride.bodies.size(); i++) {
            if (ride.bodies.get(i) == null) continue;
            Vector3f eyes = ride.bodies.get(i).getSpot(0, 16);
            state.getLocatorStates().computeIfAbsent(seats.get(i), name -> new MatrixWrapper())
                    .updateMatrix(new Matrix4f().rotation(ride.facing).translate(eyes.x, eyes.y - EYES_ABOVE_SEAT, eyes.z));
        }
    }

    private static Map<String, Entity> getSeatedRiders(PokemonEntity mount) {
        Map<String, Entity> riders = new LinkedHashMap<>();
        for (Seat seat : mount.getSeats()) {
            Entity rider = mount.getOccupiedSeats().get(seat);
            if (rider != null) riders.put(seat.getLocator(), rider);
        }
        return riders;
    }

    private static float getSpeed(PokemonEntity mount) {
        if (UltraWarpRules.isPinned(mount)) return 1;
        double speed = Math.hypot(mount.getX() - mount.xOld, mount.getZ() - mount.zOld);
        return (float) Mth.clamp((speed - SLOWEST) / (FULL_SPEED - SLOWEST), 0, 1);
    }

    private static float findFloor(PokemonEntity mount) {
        if (UltraWarpRules.isPinned(mount)) return NO_FLOOR;
        if (mount.onGround()) return 0;
        Vec3 from = mount.position().add(0, 0.5, 0);
        HitResult hit = mount.level().clip(new ClipContext(from, from.subtract(0, FLOOR_SEARCH, 0), ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, mount));
        return hit.getType() == HitResult.Type.MISS ? NO_FLOOR : (float) (hit.getLocation().y - mount.getY());
    }

    private static void holdOutHands(Map<String, ModelPart> parts, Ride ride) {
        float amount = SmoothCurve.ease((ride.seconds - ride.startedAt) / HANDS_OUT_SECONDS);
        float moving = ride.swing.get(0);
        for (HandBone bone : HANDS) bend(parts.get(bone.name), new Vector3f(bone.still).lerp(bone.moving, moving), amount);
        for (String claw : LEFT_CLAWS) bend(parts.get(claw), new Vector3f(0, 0, CLAW_CURL), amount);
        for (String claw : RIGHT_CLAWS) bend(parts.get(claw), new Vector3f(0, 0, -CLAW_CURL), amount);
    }

    private static void bend(@Nullable ModelPart part, Vector3f degrees, float amount) {
        if (part == null) return;
        part.xRot = Mth.lerp(amount, part.xRot, degrees.x * Mth.DEG_TO_RAD);
        part.yRot = Mth.lerp(amount, part.yRot, degrees.y * Mth.DEG_TO_RAD);
        part.zRot = Mth.lerp(amount, part.zRot, degrees.z * Mth.DEG_TO_RAD);
    }

    public static @Nullable RiderBody getBody(Entity rider, float partialTick) {
        if (!(rider instanceof AbstractClientPlayer) || !(rider.getVehicle() instanceof PokemonEntity mount)) return null;
        if (ChainedMount.get(mount.getPokemon()) == null) return null;
        MountedPokemonAnimationRenderController.INSTANCE.setup(mount, partialTick);
        Ride ride = RIDES.get(mount);
        int place = ride == null ? -1 : ride.riders.indexOf(rider);
        return place < 0 || place >= ride.bodies.size() ? null : ride.bodies.get(place);
    }

    public static @Nullable Vec3 getEyes(Entity rider, float partialTick) {
        if (!(rider.getVehicle() instanceof PokemonEntity mount) || Mounts.getLegend(mount.getPokemon()) == RideLegend.NONE) return null;
        RiderBody body = getBody(rider, partialTick);
        Vector3f eyes = body == null ? getSittingEyes(mount, rider, partialTick) : RIDES.get(mount).facing.transform(body.getEyes());
        return eyes == null ? null : getPos(mount, partialTick).add(new Vec3(eyes));
    }

    private static @Nullable Vector3f getSittingEyes(PokemonEntity mount, Entity rider, float partialTick) {
        if (!(mount.getDelegate() instanceof PokemonClientDelegate delegate)) return null;
        MountedPokemonAnimationRenderController.INSTANCE.setup(mount, partialTick);
        MatrixWrapper seat = delegate.getLocatorStates().get(delegate.getSeatLocator(rider));
        if (seat == null) return null;
        Vector3f up = new Vector3f(0, rider.getEyeHeight() - rider.getBbHeight() / 2 + SITS_HIGHER, 0);
        return seat.getMatrix().getNormalizedRotation(new Quaternionf()).transform(up)
                .add(seat.getMatrix().getTranslation(new Vector3f()));
    }

    public static PoseStack.Pose getModelPose(Entity rider, RiderBody body, PoseStack poseStack, float partialTick) {
        Entity mount = rider.getVehicle();
        Vec3 toMount = getPos(mount, partialTick).subtract(getPos(rider, partialTick));
        poseStack.pushPose();
        RideBody.applyBank(rider, poseStack, partialTick);
        poseStack.translate(toMount.x, toMount.y, toMount.z);
        poseStack.mulPose(RIDES.get(mount).facing);
        poseStack.mulPose(body.getModelMatrix());
        PoseStack.Pose pose = poseStack.last().copy();
        poseStack.popPose();
        return pose;
    }

    private static Vec3 getPos(Entity entity, float partialTick) {
        return new Vec3(Mth.lerp(partialTick, entity.xOld, entity.getX()), Mth.lerp(partialTick, entity.yOld, entity.getY()),
                Mth.lerp(partialTick, entity.zOld, entity.getZ()));
    }
}
