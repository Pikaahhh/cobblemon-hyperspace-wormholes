package dev.hyperspacewormholes.usum;

import io.netty.buffer.ByteBuf;
import java.util.List;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record ModelMotionPayload(int entity, float delay, List<Float> keys) implements CustomPacketPayload {
    // Each key is time, forward, up, side, pitch, yaw, roll and three sizes
    public static final int KEY_SIZE = 10;
    public static final Type<ModelMotionPayload> TYPE = new Type<>(MoveFx.id("model_motion"));
    public static final StreamCodec<ByteBuf, ModelMotionPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, ModelMotionPayload::entity,
            ByteBufCodecs.FLOAT, ModelMotionPayload::delay,
            ByteBufCodecs.FLOAT.apply(ByteBufCodecs.list(KEY_SIZE * 256)), ModelMotionPayload::keys,
            ModelMotionPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
