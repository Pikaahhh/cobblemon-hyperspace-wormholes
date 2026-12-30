package dev.hyperspacewormholes.hyperspace;

import com.mojang.math.Transformation;
import io.netty.buffer.ByteBuf;
import java.util.*;
import net.minecraft.core.particles.*;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.util.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.*;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Quaternionf;
import org.joml.Quaternionfc;
import org.joml.Vector3f;

// Hoopa's rings are item displays. Clients get every pose of an animation at once and play it themselves
final class HoopaRings {
    static final String TAG = "hyperspace_wormholes_hoopa_summon";
    static final float INNER_WIDTH = 36.4f / 16;
    static final float OUTER_WIDTH = 46.8f / 16;
    static final int RING_YELLOW = 0xF3FF00;
    static final Quaternionf FLAT = new Quaternionf().rotationX((float) Math.PI / 2);
    static final Quaternionf UPRIGHT = new Quaternionf();
    static final Quaternionf HELD_RING_ROTATION = new Quaternionf(-0.3328f, -0.4379f, -0.7883f, 0.2758f).normalize();
    private static final float SPRING = 1.4f;
    private static final double VIEW_DISTANCE = 160;

    // 8 numbers per pose: position, rotation, then size
    public record DisplayPosesPacket(int entityId, List<Float> poses) implements CustomPacketPayload {
        public static final Type<DisplayPosesPacket> TYPE = new Type<>(Hyperspace.id("hoopa_track"));
        public static final StreamCodec<ByteBuf, DisplayPosesPacket> CODEC =
                StreamCodec.composite(ByteBufCodecs.VAR_INT, DisplayPosesPacket::entityId,
                        ByteBufCodecs.FLOAT.apply(ByteBufCodecs.list()), DisplayPosesPacket::poses, DisplayPosesPacket::new);

        @Override
        public Type<DisplayPosesPacket> type() { return TYPE; }
    }

    public record PortalClipPacket(int entityId, Vec3 point, Vector3f normal, boolean enabled) implements CustomPacketPayload {
        public static final Type<PortalClipPacket> TYPE = new Type<>(Hyperspace.id("hoopa_clip"));
        public static final StreamCodec<FriendlyByteBuf, PortalClipPacket> CODEC =
                StreamCodec.composite(ByteBufCodecs.VAR_INT, PortalClipPacket::entityId,
                        StreamCodec.of(FriendlyByteBuf::writeVec3, FriendlyByteBuf::readVec3), PortalClipPacket::point,
                        ByteBufCodecs.VECTOR3F, PortalClipPacket::normal, ByteBufCodecs.BOOL, PortalClipPacket::enabled,
                        PortalClipPacket::new);

        @Override
        public Type<PortalClipPacket> type() { return TYPE; }
    }

    private HoopaRings() {}

    static void resizeRing(Display ring, float from, float to, int ticks, boolean opening) {
        List<Float> poses = new ArrayList<>();
        for (int i = 1; i <= ticks; i++) {
            float progress = i / (float) ticks;
            float eased = opening ? springOpen(progress) : springShut(progress);
            addPose(poses, Vec3.ZERO, FLAT, from + (to - from) * eased);
        }
        sendPoses(ring, poses);
        // Anyone who walks up later missed the animation and needs the final size
        Scenes.runLater(ticks + 1, () -> moveDisplay(ring, createPose(Vec3.ZERO, FLAT, to), 1));
    }

    private static float springOpen(float progress) {
        float left = progress - 1;
        return 1 + (SPRING + 1) * left * left * left + SPRING * left * left;
    }

    private static float springShut(float progress) {
        return (SPRING + 1) * progress * progress * progress - SPRING * progress * progress;
    }

    static void addPose(List<Float> poses, Vec3 offset, Quaternionf rotation, float size) {
        Collections.addAll(poses, (float) offset.x, (float) offset.y, (float) offset.z,
                rotation.x, rotation.y, rotation.z, rotation.w, size);
    }

    static void sendPoses(Display display, List<Float> poses) {
        DisplayPosesPacket packet = new DisplayPosesPacket(display.getId(), poses);
        for (ServerPlayer player : getNearbyPlayers((ServerLevel) display.level(), display.position())) {
            PacketDistributor.sendToPlayer(player, packet);
        }
    }

    private static List<ServerPlayer> getNearbyPlayers(ServerLevel level, Vec3 pos) {
        return level.getPlayers(player -> player.distanceToSqr(pos) < VIEW_DISTANCE * VIEW_DISTANCE);
    }

    static Transformation createPose(Vec3 offset, Quaternionfc rotation, float size) {
        return new Transformation(offset.toVector3f(), new Quaternionf(rotation), new Vector3f(size), new Quaternionf());
    }

    static void moveDisplay(Display display, Transformation pose, int ticks) {
        display.setTransformationInterpolationDuration(ticks);
        display.setTransformationInterpolationDelay(0);
        display.setTransformation(pose);
    }

    static Display.ItemDisplay createDisplay(ServerLevel level, Vec3 pos, ItemStack stack, Quaternionfc rotation, float size) {
        Display.ItemDisplay display = new Display.ItemDisplay(EntityType.ITEM_DISPLAY, level);
        display.setPos(pos);
        display.setItemStack(stack);
        display.setBrightnessOverride(new Brightness(15, 15));
        display.setTransformation(createPose(Vec3.ZERO, rotation, size));
        return display;
    }

    static Display.ItemDisplay createRing(ServerLevel level, Vec3 pos, float yaw, float size, float viewRange, String tag) {
        Display.ItemDisplay ring = createDisplay(level, pos, new ItemStack(ModItems.HOOPA_PORTAL_CLOSED.get()), FLAT, size);
        ring.setYRot(yaw);
        ring.setViewRange(viewRange);
        return Scenes.spawn(level, ring, tag);
    }

    static void setItem(Display.ItemDisplay display, Item item) {
        display.setItemStack(new ItemStack(item));
    }

    static void sendClip(ServerLevel level, Entity entity, Vec3 point, Vec3 normal, boolean enabled) {
        PortalClipPacket packet = new PortalClipPacket(entity.getId(), point, normal.toVector3f(), enabled);
        for (ServerPlayer player : getNearbyPlayers(level, point)) PacketDistributor.sendToPlayer(player, packet);
    }

    static DustParticleOptions createDust(int rgb, float size) {
        return new DustParticleOptions(Vec3.fromRGB24(rgb).toVector3f(), size);
    }

    static void spawnParticles(ServerLevel level, ParticleOptions type, Vec3 pos, int count, double spread, double speed) {
        level.sendParticles(type, pos.x, pos.y, pos.z, count, spread, spread, spread, speed);
    }

    static void playSound(ServerLevel level, Vec3 pos, SoundEvent sound, float volume, float pitch) {
        level.playSound(null, pos.x, pos.y, pos.z, sound, SoundSource.NEUTRAL, volume, pitch);
    }
}
