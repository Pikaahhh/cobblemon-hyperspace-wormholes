package dev.hyperspacewormholes.wormholes.ride;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.Entity;

/** Wild Pokemon that stay still, which are shown out to the whole render distance. */
public final class StaticPokemon {
    private StaticPokemon() {}

    public static boolean is(Entity entity) {
        return entity instanceof PokemonEntity pokemon && UltraDimensions.isUltra(pokemon.level())
                && pokemon.getOwnerUUID() == null
                && (pokemon.isNoAi() || pokemon.getEntityData().get(PokemonEntity.getASPECTS()).contains(PlantXurkitrees.STATUE));
    }

    public static int trackingRange(Entity entity) {
        MinecraftServer server = entity.level().getServer();
        if (server == null || !is(entity) && !RuinGuzzlord.isRuinGuzzlord(entity)) return 0;
        return server.getPlayerList().getViewDistance() * 16;
    }
}
