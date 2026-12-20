package dev.hyperspacewormholes.hyperspace;

import com.cobblemon.mod.common.Cobblemon;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.cobblemon.mod.common.pokemon.Pokemon;
import net.minecraft.server.level.ServerPlayer;

/** Recalls your Pokemon before a teleport. Cobblemon can crash the server if it removes them halfway through one. */
final class Recall {
    static void sentOut(ServerPlayer player) {
        for (Pokemon pokemon : Cobblemon.INSTANCE.getStorage().getParty(player)) {
            PokemonEntity entity = pokemon.getEntity();
            if (entity != null && !entity.isRemoved() && entity != player.getVehicle()) pokemon.recall();
        }
    }
}
