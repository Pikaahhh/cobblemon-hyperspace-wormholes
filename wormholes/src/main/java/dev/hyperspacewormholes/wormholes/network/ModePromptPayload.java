package dev.hyperspacewormholes.wormholes.network;

import dev.hyperspacewormholes.wormholes.Wormholes;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Asks the client to show the mode screen. */
public record ModePromptPayload() implements CustomPacketPayload {
    public static final ModePromptPayload INSTANCE = new ModePromptPayload();
    public static final Type<ModePromptPayload> TYPE = new Type<>(Wormholes.id("mode_prompt"));
    public static final StreamCodec<ByteBuf, ModePromptPayload> CODEC = StreamCodec.unit(INSTANCE);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
