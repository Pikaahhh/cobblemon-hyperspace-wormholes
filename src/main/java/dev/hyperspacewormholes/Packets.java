package dev.hyperspacewormholes;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.*;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

// NeoForge registers every packet at once and they wait here until then
public final class Packets {
    private static final List<Consumer<PayloadRegistrar>> PACKETS = new ArrayList<>();
    private static final Map<Type<?>, Consumer<CustomPacketPayload>> CLIENT_HANDLERS = new ConcurrentHashMap<>();

    public static <T extends CustomPacketPayload> void toClient(Type<T> type, StreamCodec<? super RegistryFriendlyByteBuf, T> codec) {
        PACKETS.add(registrar -> registrar.playToClient(type, codec,
                (payload, context) -> CLIENT_HANDLERS.getOrDefault(type, ignored -> {}).accept(payload)));
    }

    public static <T extends CustomPacketPayload> void toServer(Type<T> type, StreamCodec<? super RegistryFriendlyByteBuf, T> codec,
                                                                BiConsumer<T, ServerPlayer> handler) {
        PACKETS.add(registrar -> registrar.playToServer(type, codec,
                (payload, context) -> handler.accept(payload, (ServerPlayer) context.player())));
    }

    @SuppressWarnings("unchecked")
    public static <T extends CustomPacketPayload> void onClient(Type<T> type, Consumer<T> handler) {
        CLIENT_HANDLERS.put(type, (Consumer<CustomPacketPayload>) handler);
    }

    static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        PACKETS.forEach(packet -> packet.accept(registrar));
    }
}
