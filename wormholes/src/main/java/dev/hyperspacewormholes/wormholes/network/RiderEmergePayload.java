package dev.hyperspacewormholes.wormholes.network;

import dev.hyperspacewormholes.wormholes.Wormholes;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;

public record RiderEmergePayload(int riderId, List<Integer> passengerIds, Vec3 mouth, Vec3 landing, int emergeTicks,
                                 int settleTicks, boolean airborne) implements CustomPacketPayload {
    public static final Type<RiderEmergePayload> TYPE = new Type<>(Wormholes.id("rider_emerge"));
    public static final StreamCodec<FriendlyByteBuf, RiderEmergePayload> CODEC =
            CustomPacketPayload.codec(RiderEmergePayload::write, RiderEmergePayload::new);

    private RiderEmergePayload(FriendlyByteBuf buf) {
        this(buf.readInt(), Stream.generate(buf::readInt).limit(buf.readInt()).toList(), buf.readVec3(), buf.readVec3(), buf.readInt(),
                buf.readInt(), buf.readBoolean());
    }

    private void write(FriendlyByteBuf buf) {
        buf.writeInt(riderId).writeInt(passengerIds.size());
        passengerIds.forEach(buf::writeInt);
        buf.writeVec3(mouth);
        buf.writeVec3(landing);
        buf.writeInt(emergeTicks).writeInt(settleTicks).writeBoolean(airborne);
    }

    @Override
    public Type<RiderEmergePayload> type() { return TYPE; }
}
