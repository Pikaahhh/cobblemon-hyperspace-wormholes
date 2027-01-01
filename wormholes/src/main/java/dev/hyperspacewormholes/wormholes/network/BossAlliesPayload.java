package dev.hyperspacewormholes.wormholes.network;

import com.cobblemon.mod.common.pokemon.Gender;
import dev.hyperspacewormholes.wormholes.Wormholes;
import java.util.*;
import net.minecraft.network.chat.*;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.*;
import net.minecraft.resources.ResourceLocation;

public record BossAlliesPayload(List<Ally> allies) implements CustomPacketPayload {
    public static final Type<BossAlliesPayload> TYPE = new Type<>(Wormholes.id("boss_allies"));
    public static final StreamCodec<RegistryFriendlyByteBuf, BossAlliesPayload> CODEC =
            StreamCodec.ofMember(Ally::write, Ally::new).apply(ByteBufCodecs.list()).map(BossAlliesPayload::new, BossAlliesPayload::allies);

    public record Ally(UUID player, String playerName, ResourceLocation species, Set<String> aspects, Component name, int level,
                       Gender gender, float hp, String status) {
        private Ally(RegistryFriendlyByteBuf buf) {
            this(buf.readUUID(), buf.readUtf(), buf.readResourceLocation(), Set.copyOf(buf.readList(FriendlyByteBuf::readUtf)),
                    ComponentSerialization.STREAM_CODEC.decode(buf), buf.readVarInt(), buf.readEnum(Gender.class), buf.readFloat(),
                    buf.readUtf());
        }

        private void write(RegistryFriendlyByteBuf buf) {
            buf.writeUUID(player).writeUtf(playerName).writeResourceLocation(species);
            buf.writeCollection(aspects, FriendlyByteBuf::writeUtf);
            ComponentSerialization.STREAM_CODEC.encode(buf, name);
            buf.writeVarInt(level).writeEnum(gender).writeFloat(hp).writeUtf(status);
        }
    }

    @Override
    public Type<BossAlliesPayload> type() { return TYPE; }
}
