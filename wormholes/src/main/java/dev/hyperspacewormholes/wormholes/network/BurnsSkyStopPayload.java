package dev.hyperspacewormholes.wormholes.network;

import dev.hyperspacewormholes.wormholes.Wormholes;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record BurnsSkyStopPayload(int userId) implements CustomPacketPayload {
    public static final Type<BurnsSkyStopPayload> TYPE = new Type<>(Wormholes.id("burns_sky_stop"));
    public static final StreamCodec<ByteBuf, BurnsSkyStopPayload> CODEC =
            ByteBufCodecs.VAR_INT.map(BurnsSkyStopPayload::new, BurnsSkyStopPayload::userId);

    @Override
    public Type<BurnsSkyStopPayload> type() { return TYPE; }
}
