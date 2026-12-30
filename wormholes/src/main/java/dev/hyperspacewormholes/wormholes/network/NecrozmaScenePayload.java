package dev.hyperspacewormholes.wormholes.network;

import dev.hyperspacewormholes.wormholes.Wormholes;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

public record NecrozmaScenePayload(int kind, int entityId, int ticks, @Nullable Vec3 pos, float yaw) implements CustomPacketPayload {
    public static final int POWER_UP = 0;
    public static final int DEFEAT = 1;
    public static final Type<NecrozmaScenePayload> TYPE = new Type<>(Wormholes.id("necrozma_scene"));
    public static final StreamCodec<FriendlyByteBuf, NecrozmaScenePayload> CODEC =
            CustomPacketPayload.codec(NecrozmaScenePayload::write, NecrozmaScenePayload::read);

    public NecrozmaScenePayload(int kind, int entityId, int ticks) {
        this(kind, entityId, ticks, null, 0f);
    }

    private static NecrozmaScenePayload read(FriendlyByteBuf buf) {
        int kind = buf.readVarInt();
        int entityId = buf.readVarInt();
        int ticks = buf.readVarInt();
        if (!buf.readBoolean()) return new NecrozmaScenePayload(kind, entityId, ticks);
        return new NecrozmaScenePayload(kind, entityId, ticks, buf.readVec3(), buf.readFloat());
    }

    private void write(FriendlyByteBuf buf) {
        buf.writeVarInt(kind).writeVarInt(entityId).writeVarInt(ticks).writeBoolean(pos != null);
        if (pos == null) return;
        buf.writeVec3(pos);
        buf.writeFloat(yaw);
    }

    @Override
    public Type<NecrozmaScenePayload> type() { return TYPE; }
}
