package dev.hyperspacewormholes.usum;

import dev.hyperspacewormholes.wormholes.network.BurnsSkyPayload;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;

public record CameraShakePayload(Vec3 centre, float delay, float duration, float from, float to, float rate)
        implements CustomPacketPayload {
    public static final Type<CameraShakePayload> TYPE = new Type<>(MoveFx.id("camera_shake"));
    public static final StreamCodec<ByteBuf, CameraShakePayload> CODEC = StreamCodec.composite(
            BurnsSkyPayload.VEC3, CameraShakePayload::centre,
            ByteBufCodecs.FLOAT, CameraShakePayload::delay,
            ByteBufCodecs.FLOAT, CameraShakePayload::duration,
            ByteBufCodecs.FLOAT, CameraShakePayload::from,
            ByteBufCodecs.FLOAT, CameraShakePayload::to,
            ByteBufCodecs.FLOAT, CameraShakePayload::rate,
            CameraShakePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
