package dev.hyperspacewormholes.wormholes.boss;

import dev.hyperspacewormholes.wormholes.Wormholes;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record BossWaitPayload(int state) implements CustomPacketPayload {
    public static final int NONE = 0;
    public static final int PICKS = 1;
    public static final int PLAYERS = 2;
    public static final Type<BossWaitPayload> TYPE = new Type<>(Wormholes.id("boss_wait"));
    public static final StreamCodec<ByteBuf, BossWaitPayload> CODEC =
            ByteBufCodecs.VAR_INT.map(BossWaitPayload::new, BossWaitPayload::state);

    @Override
    public Type<BossWaitPayload> type() { return TYPE; }
}
