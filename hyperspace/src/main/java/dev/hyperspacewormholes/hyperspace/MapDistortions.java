package dev.hyperspacewormholes.hyperspace;

import dev.hyperspacewormholes.Packets;
import dev.hyperspacewormholes.wormholes.Wormholes;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

public class MapDistortions {
    private static final Map<UUID, List<Mark>> sentMarks = new HashMap<>();

    public record Mark(BlockPos pos, int stars, List<String> types, List<String> pokemon) {
        public static final StreamCodec<RegistryFriendlyByteBuf, Mark> CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, Mark::pos, ByteBufCodecs.VAR_INT, Mark::stars,
                ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()), Mark::types,
                ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()), Mark::pokemon, Mark::new);
    }

    public record Marks(List<Mark> marks) implements CustomPacketPayload {
        public static final Type<Marks> TYPE = new Type<>(Hyperspace.id("map_hyperspaces"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Marks> CODEC =
                StreamCodec.composite(Mark.CODEC.apply(ByteBufCodecs.list()), Marks::marks, Marks::new);

        @Override
        public Type<Marks> type() { return TYPE; }
    }

    public static void register() {
        Packets.toClient(Marks.TYPE, Marks.CODEC);
        Wormholes.onDisconnect((server, player) -> sentMarks.remove(player.getUUID()));
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> {
            if (event.getServer().getTickCount() % 20 == 0) sync(event.getServer());
        });
    }

    private static void sync(MinecraftServer server) {
        long now = server.overworld().getGameTime();
        List<Mark> marks = Distortions.all(server).stream()
                .filter(distortion -> !distortion.fading && distortion.facing != null && distortion.endsAt > now)
                .map(distortion -> new Mark(new BlockPos(distortion.x, distortion.y, distortion.z), distortion.stars,
                        List.copyOf(distortion.types), distortion.getPokemon())).toList();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (player.connection.hasChannel(Marks.TYPE) && !marks.equals(sentMarks.put(player.getUUID(), marks))) {
                PacketDistributor.sendToPlayer(player, new Marks(marks));
            }
        }
    }
}
