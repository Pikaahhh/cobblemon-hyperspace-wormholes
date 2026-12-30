package dev.hyperspacewormholes.wormholes.network;

import dev.hyperspacewormholes.wormholes.Wormholes;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

// mount is a RideLegend and the types are WormholeKind ids. onlyType is empty for all of them, onlyRings is just for one
public record RideStartPayload(long seed, int mount, List<WaystoneHole> waystones, boolean passenger,
                               boolean gameColours, boolean legendaries, String onlyType, int onlyRings) implements CustomPacketPayload {
    public static final Type<RideStartPayload> TYPE = new Type<>(Wormholes.id("ride_start"));
    public static final StreamCodec<FriendlyByteBuf, RideStartPayload> CODEC =
            CustomPacketPayload.codec(RideStartPayload::write, RideStartPayload::new);

    public record WaystoneHole(double distance, float x, float y, String type, String name) {
        private WaystoneHole(FriendlyByteBuf buf) {
            this(buf.readDouble(), buf.readFloat(), buf.readFloat(), buf.readUtf(), buf.readUtf());
        }

        private void write(FriendlyByteBuf buf) {
            buf.writeDouble(distance).writeFloat(x).writeFloat(y).writeUtf(type).writeUtf(name);
        }
    }

    private RideStartPayload(FriendlyByteBuf buf) {
        this(buf.readVarLong(), buf.readVarInt(), buf.readList(WaystoneHole::new), buf.readBoolean(), buf.readBoolean(),
                buf.readBoolean(), buf.readUtf(), buf.readVarInt());
    }

    private void write(FriendlyByteBuf buf) {
        buf.writeVarLong(seed).writeVarInt(mount).writeCollection(waystones, (to, hole) -> hole.write(to));
        buf.writeBoolean(passenger).writeBoolean(gameColours).writeBoolean(legendaries).writeUtf(onlyType).writeVarInt(onlyRings);
    }

    @Override
    public Type<RideStartPayload> type() { return TYPE; }
}
