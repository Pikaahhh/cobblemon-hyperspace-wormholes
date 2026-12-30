package dev.hyperspacewormholes.wormholes.network;

import dev.hyperspacewormholes.wormholes.Wormholes;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;

public record BurnsSkyPayload(int userId, int targetId, Vec3 mouth, Vec3 dir, Vec3 targetCentre, Vec3 targetFeet,
                              int travelTicks) implements CustomPacketPayload {
    public static final Type<BurnsSkyPayload> TYPE = new Type<>(Wormholes.id("burns_sky"));
    public static final StreamCodec<FriendlyByteBuf, BurnsSkyPayload> CODEC =
            CustomPacketPayload.codec(BurnsSkyPayload::write, BurnsSkyPayload::new);
    public static final StreamCodec<ByteBuf, Vec3> VEC3 = StreamCodec.composite(
            ByteBufCodecs.DOUBLE, Vec3::x,
            ByteBufCodecs.DOUBLE, Vec3::y,
            ByteBufCodecs.DOUBLE, Vec3::z,
            Vec3::new);

    private BurnsSkyPayload(FriendlyByteBuf buf) {
        this(buf.readVarInt(), buf.readVarInt(), buf.readVec3(), buf.readVec3(), buf.readVec3(), buf.readVec3(), buf.readVarInt());
    }

    private void write(FriendlyByteBuf buf) {
        buf.writeVarInt(userId).writeVarInt(targetId);
        buf.writeVec3(mouth);
        buf.writeVec3(dir);
        buf.writeVec3(targetCentre);
        buf.writeVec3(targetFeet);
        buf.writeVarInt(travelTicks);
    }

    @Override
    public Type<BurnsSkyPayload> type() { return TYPE; }
}
