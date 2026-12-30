package dev.hyperspacewormholes.wormholes.network;

import dev.hyperspacewormholes.wormholes.Wormholes;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record WarpFlashPayload(int ticks) implements CustomPacketPayload {
    public static final Type<WarpFlashPayload> TYPE = new Type<>(Wormholes.id("warp_flash"));
    public static final StreamCodec<ByteBuf, WarpFlashPayload> CODEC =
            ByteBufCodecs.VAR_INT.map(WarpFlashPayload::new, WarpFlashPayload::ticks);

    @Override
    public Type<WarpFlashPayload> type() { return TYPE; }
}
