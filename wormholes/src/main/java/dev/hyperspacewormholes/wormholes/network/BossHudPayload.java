package dev.hyperspacewormholes.wormholes.network;

import dev.hyperspacewormholes.wormholes.Wormholes;
import java.util.Map;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record BossHudPayload(int entityId, String name, int level, float hp, Map<String, Integer> stages,
                             boolean shown, String status) implements CustomPacketPayload {
    public static final Type<BossHudPayload> TYPE = new Type<>(Wormholes.id("boss_hud"));
    public static final StreamCodec<FriendlyByteBuf, BossHudPayload> CODEC =
            CustomPacketPayload.codec(BossHudPayload::write, BossHudPayload::new);

    private BossHudPayload(FriendlyByteBuf buf) {
        this(buf.readVarInt(), buf.readUtf(), buf.readVarInt(), buf.readFloat(),
                buf.readMap(FriendlyByteBuf::readUtf, FriendlyByteBuf::readVarInt), buf.readBoolean(), buf.readUtf());
    }

    private void write(FriendlyByteBuf buf) {
        buf.writeVarInt(entityId).writeUtf(name).writeVarInt(level).writeFloat(hp);
        buf.writeMap(stages, FriendlyByteBuf::writeUtf, FriendlyByteBuf::writeVarInt);
        buf.writeBoolean(shown).writeUtf(status);
    }

    @Override
    public Type<BossHudPayload> type() { return TYPE; }
}
