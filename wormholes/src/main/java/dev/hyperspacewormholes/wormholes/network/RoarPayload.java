package dev.hyperspacewormholes.wormholes.network;

import dev.hyperspacewormholes.wormholes.Wormholes;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record RoarPayload(int entityId) implements CustomPacketPayload {
    public static final Type<RoarPayload> TYPE = new Type<>(Wormholes.id("roar"));
    public static final StreamCodec<ByteBuf, RoarPayload> CODEC =
            ByteBufCodecs.VAR_INT.map(RoarPayload::new, RoarPayload::entityId);

    @Override
    public Type<RoarPayload> type() { return TYPE; }
}
