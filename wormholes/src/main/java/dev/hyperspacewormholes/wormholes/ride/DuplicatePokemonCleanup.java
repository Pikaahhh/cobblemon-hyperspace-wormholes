package dev.hyperspacewormholes.wormholes.ride;

import com.cobblemon.mod.common.Cobblemon;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.cobblemon.mod.common.pokemon.Pokemon;
import dev.hyperspacewormholes.wormholes.Wormholes;
import java.util.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

public final class DuplicatePokemonCleanup {
    private static final int CHECK_AFTER_TICKS = 40;
    private static final Deque<PendingCheck> PENDING = new ArrayDeque<>();
    private static int ticks;

    private record PendingCheck(PokemonEntity entity, int checkAt) {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> PENDING.clear());
        Wormholes.onEntityLoad((entity, level) -> {
            if (!(entity instanceof PokemonEntity pokemon) || !pokemon.getPokemon().isPlayerOwned()) return;
            PENDING.add(new PendingCheck(pokemon, ticks + CHECK_AFTER_TICKS));
        });
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> {
            ticks++;
            while (!PENDING.isEmpty() && PENDING.peek().checkAt() <= ticks) removeDuplicate(event.getServer(), PENDING.poll().entity());
        });
    }

    private static void removeDuplicate(MinecraftServer server, PokemonEntity entity) {
        ServerPlayer owner = server.getPlayerList().getPlayer(entity.getPokemon().getOwnerUUID());
        if (owner == null || entity.isRemoved() || entity.isVehicle()) return;
        for (Pokemon pokemon : Cobblemon.INSTANCE.getStorage().getParty(owner)) {
            if (pokemon.getUuid().equals(entity.getPokemon().getUuid()) && pokemon.getEntity() != entity) entity.discard();
        }
    }
}
