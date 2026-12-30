package dev.hyperspacewormholes.wormholes.network;

import dev.hyperspacewormholes.wormholes.Wormholes;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record RideFollowPayload(double progress, float offX, float offY) implements CustomPacketPayload {
    public static final Type<RideFollowPayload> TYPE = new Type<>(Wormholes.id("ride_follow"));
    public static final StreamCodec<ByteBuf, RideFollowPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.DOUBLE, RideFollowPayload::progress,
            ByteBufCodecs.FLOAT, RideFollowPayload::offX,
            ByteBufCodecs.FLOAT, RideFollowPayload::offY,
            RideFollowPayload::new);

    @Override
    public Type<RideFollowPayload> type() { return TYPE; }
}
