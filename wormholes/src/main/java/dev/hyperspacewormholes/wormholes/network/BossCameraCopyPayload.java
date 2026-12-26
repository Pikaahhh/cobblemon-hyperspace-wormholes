package dev.hyperspacewormholes.wormholes.network;

import dev.hyperspacewormholes.wormholes.Wormholes;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Sends the text that /boss camera copies to the clipboard. */
public record BossCameraCopyPayload(String text) implements CustomPacketPayload {
    public static final Type<BossCameraCopyPayload> TYPE = new Type<>(Wormholes.id("boss_camera_copy"));
    public static final StreamCodec<ByteBuf, BossCameraCopyPayload> CODEC =
            StreamCodec.composite(ByteBufCodecs.STRING_UTF8, BossCameraCopyPayload::text, BossCameraCopyPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
