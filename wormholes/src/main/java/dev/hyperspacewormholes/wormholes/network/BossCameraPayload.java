package dev.hyperspacewormholes.wormholes.network;

import dev.hyperspacewormholes.wormholes.Wormholes;
import dev.hyperspacewormholes.wormholes.boss.BossCamera;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;

/** Sends a boss's battle camera to the client. */
public record BossCameraPayload(int entityId, BossCamera camera) implements CustomPacketPayload {
    public static final Type<BossCameraPayload> TYPE = new Type<>(Wormholes.id("boss_camera"));
    public static final StreamCodec<ByteBuf, BossCameraPayload> CODEC = StreamCodec.of((buf, p) -> {
        ByteBufCodecs.VAR_INT.encode(buf, p.entityId());
        write(buf, p.camera().position());
        buf.writeBoolean(p.camera().look() != null);
        if (p.camera().look() != null) write(buf, p.camera().look());
        buf.writeFloat(p.camera().fov());
        buf.writeByte(p.camera().facing().ordinal());
    }, buf -> new BossCameraPayload(ByteBufCodecs.VAR_INT.decode(buf),
            new BossCamera(read(buf), buf.readBoolean() ? read(buf) : null, buf.readFloat(),
                    BossCamera.Facing.values()[buf.readByte()])));

    private static void write(ByteBuf buf, Vec3 v) {
        buf.writeDouble(v.x);
        buf.writeDouble(v.y);
        buf.writeDouble(v.z);
    }

    private static Vec3 read(ByteBuf buf) {
        return new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble());
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
