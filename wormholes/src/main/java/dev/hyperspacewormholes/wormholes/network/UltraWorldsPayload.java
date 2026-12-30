package dev.hyperspacewormholes.wormholes.network;

import dev.hyperspacewormholes.wormholes.Wormholes;
import io.netty.buffer.ByteBuf;
import java.util.*;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record UltraWorldsPayload(Map<ResourceLocation, String> worlds, Map<ResourceLocation, String> wormholes)
        implements CustomPacketPayload {
    public static final Type<UltraWorldsPayload> TYPE = new Type<>(Wormholes.id("ultra_worlds"));
    private static final StreamCodec<ByteBuf, Map<ResourceLocation, String>> FILES =
            ByteBufCodecs.map(HashMap::new, ResourceLocation.STREAM_CODEC, ByteBufCodecs.stringUtf8(1 << 20));
    public static final StreamCodec<ByteBuf, UltraWorldsPayload> CODEC = StreamCodec.composite(
            FILES, UltraWorldsPayload::worlds, FILES, UltraWorldsPayload::wormholes, UltraWorldsPayload::new);

    @Override
    public Type<UltraWorldsPayload> type() { return TYPE; }
}
