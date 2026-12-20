package dev.hyperspacewormholes.wormholes.boss;

import dev.hyperspacewormholes.wormholes.Wormholes;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.UUID;

/**
 * Says which entity draws a trainer's copy of a boss, as Cobblemon only looks a battler up by its own uuid. -1
 * drops the link.
 */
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
