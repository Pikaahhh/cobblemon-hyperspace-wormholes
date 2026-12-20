package dev.hyperspacewormholes.wormholes.network;

import dev.hyperspacewormholes.wormholes.Wormholes;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** From the roar key, or the key for a waystone wormhole. */
public record RoarRequestPayload(boolean waystones) implements CustomPacketPayload {
    public static final Type<RoarRequestPayload> TYPE = new Type<>(Wormholes.id("roar_request"));
    public static final StreamCodec<ByteBuf, RoarRequestPayload> CODEC =
            ByteBufCodecs.BOOL.map(RoarRequestPayload::new, RoarRequestPayload::waystones);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
