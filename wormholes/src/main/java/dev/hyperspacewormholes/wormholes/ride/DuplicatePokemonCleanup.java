package dev.hyperspacewormholes.wormholes.ride;

import com.cobblemon.mod.common.Cobblemon;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.cobblemon.mod.common.pokemon.Pokemon;
import java.util.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

public final class DuplicatePokemonCleanup {
    private static final int CHECK_AFTER_TICKS = 40;
    private static final Deque<PendingCheck> PENDING = new ArrayDeque<>();
    private static int ticks;

    private record PendingCheck(PokemonEntity entity, int checkAt) {}

    public static void register() {
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> PENDING.clear());
        ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
            if (!(entity instanceof PokemonEntity pokemon) || !pokemon.getPokemon().isPlayerOwned()) return;
            PENDING.add(new PendingCheck(pokemon, ticks + CHECK_AFTER_TICKS));
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            ticks++;
            while (!PENDING.isEmpty() && PENDING.peek().checkAt() <= ticks) removeDuplicate(server, PENDING.poll().entity());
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
