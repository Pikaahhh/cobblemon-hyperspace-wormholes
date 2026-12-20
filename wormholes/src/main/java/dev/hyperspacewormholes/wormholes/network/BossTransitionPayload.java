package dev.hyperspacewormholes.wormholes.network;

import dev.hyperspacewormholes.wormholes.Wormholes;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Plays a boss screen transition. Everything is in ticks: the white flashes, the bars closing, the black, the
 * bars opening, then how long the HUD stays hidden. The server moves things while the screen is black.
 */
public record BossTransitionPayload(boolean vertical, int flash, int close, int hold, int open, int ui) implements CustomPacketPayload {
    public static final Type<BossTransitionPayload> TYPE = new Type<>(Wormholes.id("boss_transition"));
    public static final StreamCodec<ByteBuf, BossTransitionPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, BossTransitionPayload::vertical,
            ByteBufCodecs.VAR_INT, BossTransitionPayload::flash,
            ByteBufCodecs.VAR_INT, BossTransitionPayload::close,
            ByteBufCodecs.VAR_INT, BossTransitionPayload::hold,
            ByteBufCodecs.VAR_INT, BossTransitionPayload::open,
            ByteBufCodecs.VAR_INT, BossTransitionPayload::ui,
            BossTransitionPayload::new);

    public int black() {
        return flash + close;
    }

    public int length() {
        return flash + close + hold + open;
    }

    public BossTransitionPayload hidingUi(int ticks) {
        return new BossTransitionPayload(vertical, flash, close, hold, open, ticks);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
