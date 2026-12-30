package dev.hyperspacewormholes.wormholes.network;

import dev.hyperspacewormholes.wormholes.Wormholes;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record RoarRequestPayload(boolean waystones) implements CustomPacketPayload {
    public static final Type<RoarRequestPayload> TYPE = new Type<>(Wormholes.id("roar_request"));
    public static final StreamCodec<ByteBuf, RoarRequestPayload> CODEC =
            ByteBufCodecs.BOOL.map(RoarRequestPayload::new, RoarRequestPayload::waystones);

    @Override
    public Type<RoarRequestPayload> type() { return TYPE; }
}
