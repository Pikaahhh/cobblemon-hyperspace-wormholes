package dev.hyperspacewormholes.hyperspace;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import dev.hyperspacewormholes.Packets;
import dev.hyperspacewormholes.wormholes.boss.*;
import dev.hyperspacewormholes.wormholes.ride.WormholeDestinations;
import io.netty.buffer.ByteBuf;
import java.util.*;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.*;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

public final class HoopaEvent {
    static final String TAG = "hyperspace_wormholes_hoopa_event";
    private static final Map<Integer, HoopaFight> FIGHTS = new HashMap<>();

    public record GlitchPacket(int ticks) implements CustomPacketPayload {
        public static final Type<GlitchPacket> TYPE = new Type<>(Hyperspace.id("hoopa_glitch"));
        public static final StreamCodec<ByteBuf, GlitchPacket> CODEC =
                StreamCodec.composite(ByteBufCodecs.VAR_INT, GlitchPacket::ticks, GlitchPacket::new);

        @Override
        public Type<GlitchPacket> type() { return TYPE; }
    }

    private HoopaEvent() {}

    public static void register() {
        Packets.toClient(GlitchPacket.TYPE, GlitchPacket.CODEC);
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) ->
                FIGHTS.entrySet().removeIf(each -> !tick(each.getKey(), each.getValue())));
        Scenes.removeLeftovers(TAG);
        BossArena.blockSendOuts(player -> FIGHTS.values().stream().anyMatch(fight -> fight.isOpeningFor(player)));
        NeoForge.EVENT_BUS.addListener((PlayerInteractEvent.EntityInteract click) -> {
            if (!(click.getEntity() instanceof ServerPlayer clicker)) return;
            for (HoopaFight fight : FIGHTS.values()) {
                if (!fight.isHoopa(click.getTarget())) continue;
                if (click.getHand() == InteractionHand.MAIN_HAND) fight.markReady(clicker);
                click.setCancellationResult(InteractionResult.SUCCESS);
                click.setCanceled(true);
                return;
            }
        });
        NeoForge.EVENT_BUS.addListener((ServerStoppingEvent event) -> {
            FIGHTS.values().forEach(HoopaFight::remove);
            FIGHTS.clear();
        });
    }

    private static boolean tick(int island, HoopaFight fight) {
        try {
            fight.tick();
            return true;
        } catch (RuntimeException ex) {
            Hyperspace.LOGGER.error("[hoopa] the event on island {} failed", island, ex);
            fight.remove();
            return false;
        }
    }

    public static void enter(ServerPlayer player, int island) {
        HoopaFight fight = FIGHTS.get(island);
        if (fight == null) {
            FIGHTS.put(island, new HoopaFight(player, island));
            String name = player.getName().getString();
            Hyperspace.LOGGER.debug("[hoopa] {} started the Hoopa Unbound event on island {}", name, island);
            return;
        }
        if (!fight.isCountingDown()) PacketDistributor.sendToPlayer(player, new GlitchPacket(1));
        fight.enter(player);
    }

    static boolean splice(ServerPlayer player) {
        WorldData.Trip trip = WorldData.get(player.server).trips.get(player.getUUID());
        if (trip == null || !isRunning(trip.island)) return false;
        return FIGHTS.get(trip.island).spliceOut(player);
    }

    public static boolean isRunning(int island) {
        return FIGHTS.containsKey(island);
    }

    public static boolean isPortalLocked(int island) {
        return isRunning(island) && !FIGHTS.get(island).isPortalOpen();
    }

    public static boolean isCountingDown(int island) {
        return isRunning(island) && FIGHTS.get(island).isCountingDown();
    }

    public static @Nullable Component getGlitchedClock(int island, String time) {
        if (!isRunning(island)) return null;
        return FIGHTS.get(island).getGlitchedClock(time);
    }

    public static MutableComponent scrambleText(String text, int chars) {
        return Component.empty().append(Component.literal(text.substring(0, chars)).withStyle(ChatFormatting.OBFUSCATED))
                .append(Component.literal(text.substring(chars)));
    }

    static PokemonEntity makeUntouchable(PokemonEntity pokemon) {
        pokemon.setInvulnerable(true);
        pokemon.getEntityData().set(PokemonEntity.getUNBATTLEABLE(), true);
        pokemon.addTag(WormholeDestinations.STAYS_PUT);
        return Scenes.trackEntity(pokemon, TAG);
    }

    static boolean isEventEntity(Entity entity) {
        return entity.getTags().contains(TAG) || entity.getTags().contains(Boss.TAG);
    }

    public static void endEvent(int island) {
        HoopaFight fight = FIGHTS.remove(island);
        if (fight != null) fight.remove();
    }
}
