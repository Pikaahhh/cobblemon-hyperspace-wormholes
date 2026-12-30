package dev.hyperspacewormholes.wormholes.network;

import dev.hyperspacewormholes.wormholes.Wormholes;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record UltraBurstPayload(int entityId, int ticks) implements CustomPacketPayload {
    public static final Type<UltraBurstPayload> TYPE = new Type<>(Wormholes.id("ultra_burst"));
    public static final StreamCodec<ByteBuf, UltraBurstPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, UltraBurstPayload::entityId,
            ByteBufCodecs.VAR_INT, UltraBurstPayload::ticks,
            UltraBurstPayload::new);

    @Override
    public Type<UltraBurstPayload> type() { return TYPE; }
}
