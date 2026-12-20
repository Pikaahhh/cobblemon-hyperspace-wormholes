package dev.hyperspacewormholes.wormholes.boss;

import dev.hyperspacewormholes.wormholes.Wormholes;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Cobblemon fixes the number of slots when a battle starts, so this has to arrive before the packets that fill
 * the new ones.
 */
public record BossSlotsPayload(int count) implements CustomPacketPayload {
    public static final Type<BossSlotsPayload> TYPE = new Type<>(Wormholes.id("boss_slots"));
    public static final StreamCodec<ByteBuf, BossSlotsPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, BossSlotsPayload::count,
            BossSlotsPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
