package dev.hyperspacewormholes.wormholes.network;

import dev.hyperspacewormholes.wormholes.Wormholes;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record MinibossCameraPayload(double x, double y, double z, double lookX, double lookY, double lookZ, float fov)
        implements CustomPacketPayload {
    public static final Type<MinibossCameraPayload> TYPE = new Type<>(Wormholes.id("miniboss_camera"));
    public static final StreamCodec<ByteBuf, MinibossCameraPayload> CODEC = StreamCodec.of((buf, p) -> {
        buf.writeDouble(p.x);
        buf.writeDouble(p.y);
        buf.writeDouble(p.z);
        buf.writeDouble(p.lookX);
        buf.writeDouble(p.lookY);
        buf.writeDouble(p.lookZ);
        buf.writeFloat(p.fov);
    }, buf -> new MinibossCameraPayload(buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readDouble(),
            buf.readDouble(), buf.readFloat()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
