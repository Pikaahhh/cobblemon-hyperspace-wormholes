package dev.hyperspacewormholes.wormholes.network;

import dev.hyperspacewormholes.wormholes.Wormholes;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record ModeChoicePayload(String mode) implements CustomPacketPayload {
    public static final Type<ModeChoicePayload> TYPE = new Type<>(Wormholes.id("mode_choice"));
    public static final StreamCodec<ByteBuf, ModeChoicePayload> CODEC =
            ByteBufCodecs.STRING_UTF8.map(ModeChoicePayload::new, ModeChoicePayload::mode);

    @Override
    public Type<ModeChoicePayload> type() { return TYPE; }
}
