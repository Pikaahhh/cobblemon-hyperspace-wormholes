package dev.hyperspacewormholes.wormholes.network;

import dev.hyperspacewormholes.wormholes.Wormholes;
import dev.hyperspacewormholes.wormholes.boss.BossCamera;
import io.netty.buffer.ByteBuf;
import java.util.Optional;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record BossCameraPayload(int entityId, BossCamera camera) implements CustomPacketPayload {
    public static final Type<BossCameraPayload> TYPE = new Type<>(Wormholes.id("boss_camera"));
    public static final StreamCodec<ByteBuf, BossCameraPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, BossCameraPayload::entityId,
            BurnsSkyPayload.VEC3, payload -> payload.camera.position(),
            ByteBufCodecs.optional(BurnsSkyPayload.VEC3), payload -> Optional.ofNullable(payload.camera.look()),
            ByteBufCodecs.FLOAT, payload -> payload.camera.fov(),
            ByteBufCodecs.BYTE, payload -> (byte) payload.camera.facing().ordinal(),
            (entityId, position, look, fov, facing) -> new BossCameraPayload(entityId,
                    new BossCamera(position, look.orElse(null), fov, BossCamera.Facing.values()[facing])));

    @Override
    public Type<BossCameraPayload> type() { return TYPE; }
}
