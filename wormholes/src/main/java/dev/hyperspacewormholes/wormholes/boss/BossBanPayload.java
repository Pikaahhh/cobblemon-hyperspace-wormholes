package dev.hyperspacewormholes.wormholes.boss;

import dev.hyperspacewormholes.wormholes.Wormholes;
import io.netty.buffer.ByteBuf;
import java.util.List;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record BossBanPayload(List<String> moves) implements CustomPacketPayload {
    public static final Type<BossBanPayload> TYPE = new Type<>(Wormholes.id("boss_ban"));
    public static final StreamCodec<ByteBuf, BossBanPayload> CODEC =
            ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()).map(BossBanPayload::new, BossBanPayload::moves);

    @Override
    public Type<BossBanPayload> type() { return TYPE; }
}
