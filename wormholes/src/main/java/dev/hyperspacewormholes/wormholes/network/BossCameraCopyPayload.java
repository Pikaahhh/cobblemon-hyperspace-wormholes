package dev.hyperspacewormholes.wormholes.network;

import dev.hyperspacewormholes.wormholes.Wormholes;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record BossCameraCopyPayload(String text) implements CustomPacketPayload {
    public static final Type<BossCameraCopyPayload> TYPE = new Type<>(Wormholes.id("boss_camera_copy"));
    public static final StreamCodec<ByteBuf, BossCameraCopyPayload> CODEC =
            ByteBufCodecs.STRING_UTF8.map(BossCameraCopyPayload::new, BossCameraCopyPayload::text);

    @Override
    public Type<BossCameraCopyPayload> type() { return TYPE; }
}
