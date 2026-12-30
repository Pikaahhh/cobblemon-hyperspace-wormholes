package dev.hyperspacewormholes.wormholes.boss;

import dev.hyperspacewormholes.wormholes.Wormholes;
import io.netty.buffer.ByteBuf;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record BossLinkPayload(UUID pokemon, int entityId) implements CustomPacketPayload {
    public static final Type<BossLinkPayload> TYPE = new Type<>(Wormholes.id("boss_link"));
    public static final StreamCodec<ByteBuf, BossLinkPayload> CODEC = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC, BossLinkPayload::pokemon,
            ByteBufCodecs.VAR_INT, BossLinkPayload::entityId,
            BossLinkPayload::new);

    @Override
    public Type<BossLinkPayload> type() { return TYPE; }
}
