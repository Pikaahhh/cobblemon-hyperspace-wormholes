package dev.hyperspacewormholes.wormholes.network;

import dev.hyperspacewormholes.wormholes.Wormholes;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** It becomes Ultra Necrozma after this many ticks. */
public record UltraBurstPayload(int entityId, int ticks) implements CustomPacketPayload {
    public static final Type<UltraBurstPayload> TYPE = new Type<>(Wormholes.id("ultra_burst"));
    public static final StreamCodec<ByteBuf, UltraBurstPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, UltraBurstPayload::entityId,
            ByteBufCodecs.VAR_INT, UltraBurstPayload::ticks,
            UltraBurstPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
