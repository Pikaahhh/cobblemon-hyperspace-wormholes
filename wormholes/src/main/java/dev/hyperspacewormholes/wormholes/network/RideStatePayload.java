package dev.hyperspacewormholes.wormholes.network;

import dev.hyperspacewormholes.wormholes.Wormholes;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record RideStatePayload(double progress, float offX, float offY) implements CustomPacketPayload {
    public static final Type<RideStatePayload> TYPE = new Type<>(Wormholes.id("ride_state"));
    public static final StreamCodec<ByteBuf, RideStatePayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.DOUBLE, RideStatePayload::progress,
            ByteBufCodecs.FLOAT, RideStatePayload::offX,
            ByteBufCodecs.FLOAT, RideStatePayload::offY,
            RideStatePayload::new);

    @Override
    public Type<RideStatePayload> type() { return TYPE; }
}
