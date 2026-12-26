package dev.hyperspacewormholes.wormholes.network;

import dev.hyperspacewormholes.wormholes.Wormholes;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.HashMap;
import java.util.Map;

/** Sends the Ultra Beast world files to the client. */
public record UltraWorldsPayload(Map<ResourceLocation, String> worlds) implements CustomPacketPayload {
    public static final Type<UltraWorldsPayload> TYPE = new Type<>(Wormholes.id("ultra_worlds"));
    private static final int MAX_LENGTH = 1 << 20;
    public static final StreamCodec<ByteBuf, UltraWorldsPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.map(HashMap::new, ResourceLocation.STREAM_CODEC, ByteBufCodecs.stringUtf8(MAX_LENGTH)),
            UltraWorldsPayload::worlds,
            UltraWorldsPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
