package dev.hyperspacewormholes.wormholes.boss;

import dev.hyperspacewormholes.wormholes.Wormholes;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record BossSeenPayload() implements CustomPacketPayload {
    public static final Type<BossSeenPayload> TYPE = new Type<>(Wormholes.id("boss_seen"));
    public static final StreamCodec<ByteBuf, BossSeenPayload> CODEC = StreamCodec.unit(new BossSeenPayload());

    @Override
    public Type<BossSeenPayload> type() { return TYPE; }
}
