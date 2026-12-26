package dev.hyperspacewormholes.wormholes.boss;

import dev.hyperspacewormholes.wormholes.Wormholes;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.UUID;

/** Tells a client which entity stands in for a trainer's copy of a boss. */
public record BossLinkPayload(UUID pokemon, int entityId) implements CustomPacketPayload {
    public static final Type<BossLinkPayload> TYPE = new Type<>(Wormholes.id("boss_link"));
    public static final StreamCodec<ByteBuf, BossLinkPayload> CODEC = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC, BossLinkPayload::pokemon,
            ByteBufCodecs.VAR_INT, BossLinkPayload::entityId,
            BossLinkPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
