package dev.hyperspacewormholes.wormholes.boss;

import dev.hyperspacewormholes.wormholes.Wormholes;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record BossSlotsPayload(int count) implements CustomPacketPayload {
    public static final Type<BossSlotsPayload> TYPE = new Type<>(Wormholes.id("boss_slots"));
    public static final StreamCodec<ByteBuf, BossSlotsPayload> CODEC =
            ByteBufCodecs.VAR_INT.map(BossSlotsPayload::new, BossSlotsPayload::count);

    @Override
    public Type<BossSlotsPayload> type() { return TYPE; }
}
