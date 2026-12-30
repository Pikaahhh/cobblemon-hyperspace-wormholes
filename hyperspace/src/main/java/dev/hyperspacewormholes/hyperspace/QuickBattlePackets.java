package dev.hyperspacewormholes.hyperspace;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public class QuickBattlePackets {
    public record BallAttack(int targetId, int slot, int contactTicks, Optional<UUID> pokemon, boolean canRun) implements CustomPacketPayload {
        public static final Type<BallAttack> TYPE = new Type<>(Hyperspace.id("ball_attack"));
        public static final StreamCodec<RegistryFriendlyByteBuf, BallAttack> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, BallAttack::targetId, ByteBufCodecs.VAR_INT, BallAttack::slot,
                ByteBufCodecs.VAR_INT, BallAttack::contactTicks, ByteBufCodecs.optional(UUIDUtil.STREAM_CODEC), BallAttack::pokemon,
                ByteBufCodecs.BOOL, BallAttack::canRun, BallAttack::new);

        @Override
        public Type<BallAttack> type() { return TYPE; }
    }

    public record MonitorAttack(BlockPos pos, int slot, int contactTicks, Optional<UUID> pokemon, boolean canRun) implements CustomPacketPayload {
        public static final Type<MonitorAttack> TYPE = new Type<>(Hyperspace.id("monitor_attack"));
        public static final StreamCodec<RegistryFriendlyByteBuf, MonitorAttack> CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, MonitorAttack::pos, ByteBufCodecs.VAR_INT, MonitorAttack::slot,
                ByteBufCodecs.VAR_INT, MonitorAttack::contactTicks, ByteBufCodecs.optional(UUIDUtil.STREAM_CODEC), MonitorAttack::pokemon,
                ByteBufCodecs.BOOL, MonitorAttack::canRun, MonitorAttack::new);

        @Override
        public Type<MonitorAttack> type() { return TYPE; }
    }

    public record Aim(Optional<UUID> pokemon) implements CustomPacketPayload {
        public static final Type<Aim> TYPE = new Type<>(Hyperspace.id("ball_aim"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Aim> CODEC =
                StreamCodec.composite(ByteBufCodecs.optional(UUIDUtil.STREAM_CODEC), Aim::pokemon, Aim::new);

        @Override
        public Type<Aim> type() { return TYPE; }
    }

    public record MoveInfo(String name, int pp, int maxPp, int cooldown) {
        public static final StreamCodec<RegistryFriendlyByteBuf, MoveInfo> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, MoveInfo::name, ByteBufCodecs.VAR_INT, MoveInfo::pp, ByteBufCodecs.VAR_INT, MoveInfo::maxPp,
                ByteBufCodecs.VAR_INT, MoveInfo::cooldown, MoveInfo::new);
    }

    public record MoveList(List<MoveInfo> moves, boolean busy) implements CustomPacketPayload {
        public static final Type<MoveList> TYPE = new Type<>(Hyperspace.id("ball_moves"));
        public static final StreamCodec<RegistryFriendlyByteBuf, MoveList> CODEC =
                StreamCodec.composite(MoveInfo.CODEC.apply(ByteBufCodecs.list()), MoveList::moves, ByteBufCodecs.BOOL,
                        MoveList::busy, MoveList::new);

        @Override
        public Type<MoveList> type() { return TYPE; }
    }
}
