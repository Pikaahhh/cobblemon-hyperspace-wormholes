package dev.hyperspacewormholes.wormholes.network;

import dev.hyperspacewormholes.wormholes.Wormholes;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.HashMap;
import java.util.Map;

/** Sends what a boss's health bar shows to the client. */
public record BossHudPayload(int entityId, String name, int level, float hp, Map<String, Integer> stages, boolean shown,
                             String status)
        implements CustomPacketPayload {
    public static final Type<BossHudPayload> TYPE = new Type<>(Wormholes.id("boss_hud"));
    private static final StreamCodec<ByteBuf, Map<String, Integer>> STAGES =
            ByteBufCodecs.map(HashMap::new, ByteBufCodecs.STRING_UTF8, ByteBufCodecs.VAR_INT);
    public static final StreamCodec<ByteBuf, BossHudPayload> CODEC = StreamCodec.of((buf, p) -> {
        ByteBufCodecs.VAR_INT.encode(buf, p.entityId());
        ByteBufCodecs.STRING_UTF8.encode(buf, p.name());
        ByteBufCodecs.VAR_INT.encode(buf, p.level());
        ByteBufCodecs.FLOAT.encode(buf, p.hp());
        STAGES.encode(buf, p.stages());
        ByteBufCodecs.BOOL.encode(buf, p.shown());
        ByteBufCodecs.STRING_UTF8.encode(buf, p.status());
    }, buf -> new BossHudPayload(ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.STRING_UTF8.decode(buf),
            ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.FLOAT.decode(buf), STAGES.decode(buf),
            ByteBufCodecs.BOOL.decode(buf), ByteBufCodecs.STRING_UTF8.decode(buf)));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
