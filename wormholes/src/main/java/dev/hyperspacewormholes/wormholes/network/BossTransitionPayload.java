package dev.hyperspacewormholes.wormholes.network;

import dev.hyperspacewormholes.wormholes.Wormholes;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record BossTransitionPayload(boolean vertical, int flash, int close, int hold, int open,
                                    int hideUiTicks) implements CustomPacketPayload {
    public static final Type<BossTransitionPayload> TYPE = new Type<>(Wormholes.id("boss_transition"));
    public static final StreamCodec<ByteBuf, BossTransitionPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, BossTransitionPayload::vertical,
            ByteBufCodecs.VAR_INT, BossTransitionPayload::flash,
            ByteBufCodecs.VAR_INT, BossTransitionPayload::close,
            ByteBufCodecs.VAR_INT, BossTransitionPayload::hold,
            ByteBufCodecs.VAR_INT, BossTransitionPayload::open,
            ByteBufCodecs.VAR_INT, BossTransitionPayload::hideUiTicks,
            BossTransitionPayload::new);

    public int getBlackTick() {
        return flash + close;
    }

    public int getLength() {
        return flash + close + hold + open;
    }

    public BossTransitionPayload withHiddenUi(int ticks) {
        return new BossTransitionPayload(vertical, flash, close, hold, open, ticks);
    }

    @Override
    public Type<BossTransitionPayload> type() {
        return TYPE;
    }
}
