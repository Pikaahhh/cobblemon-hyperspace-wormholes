package dev.hyperspacewormholes.hyperspace;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import dev.hyperspacewormholes.Packets;
import dev.hyperspacewormholes.wormholes.Wormholes;
import io.netty.buffer.ByteBuf;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.network.PacketDistributor;

public class OtherPlayersLegendaries {
    public static final Set<Integer> hiddenIds = ConcurrentHashMap.newKeySet();
    private static final Map<UUID, List<Integer>> sentIds = new HashMap<>();

    public record HiddenBossesPacket(List<Integer> ids) implements CustomPacketPayload {
        public static final Type<HiddenBossesPacket> TYPE = new Type<>(Hyperspace.id("hidden_bosses"));
        public static final StreamCodec<ByteBuf, HiddenBossesPacket> CODEC =
                StreamCodec.composite(ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list()), HiddenBossesPacket::ids, HiddenBossesPacket::new);

        @Override
        public Type<HiddenBossesPacket> type() { return TYPE; }
    }

    public static void register() {
        Packets.toClient(HiddenBossesPacket.TYPE, HiddenBossesPacket.CODEC);
        Wormholes.onDisconnect((server, player) -> sentIds.remove(player.getUUID()));
    }

    public static void sync(ServerLevel level) {
        List<? extends PokemonEntity> bosses = Spawns.getWild(level).stream()
                .filter(entity -> BossSpawns.isBoss(entity.getPokemon())).toList();
        for (ServerPlayer player : level.players()) {
            if (!player.connection.hasChannel(HiddenBossesPacket.TYPE)) continue;
            List<Integer> ids = bosses.stream().filter(boss -> HyperspaceBosses.belongsToSomeoneElse(boss.getPokemon(), player))
                    .map(Entity::getId).toList();
            if (!ids.equals(sentIds.put(player.getUUID(), ids))) PacketDistributor.sendToPlayer(player, new HiddenBossesPacket(ids));
        }
    }

    public static boolean isHidden(Entity entity) {
        return !hiddenIds.isEmpty() && entity.level().isClientSide() && entity.level().dimension().equals(Hyperspace.HYPERSPACE)
                && hiddenIds.contains(entity.getId());
    }
}
