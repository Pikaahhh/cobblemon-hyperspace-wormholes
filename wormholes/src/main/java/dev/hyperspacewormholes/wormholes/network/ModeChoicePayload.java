package dev.hyperspacewormholes.wormholes.network;

import dev.hyperspacewormholes.wormholes.Wormholes;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Tells the server which mode the player picked. */
public record ModeChoicePayload(String mode) implements CustomPacketPayload {
    public static final Type<ModeChoicePayload> TYPE = new Type<>(Wormholes.id("mode_choice"));
    public static final StreamCodec<ByteBuf, ModeChoicePayload> CODEC =
            ByteBufCodecs.STRING_UTF8.map(ModeChoicePayload::new, ModeChoicePayload::mode);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
