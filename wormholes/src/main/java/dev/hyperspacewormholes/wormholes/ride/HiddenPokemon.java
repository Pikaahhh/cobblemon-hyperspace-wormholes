package dev.hyperspacewormholes.wormholes.ride;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import java.util.*;
import net.minecraft.world.phys.Vec3;

final class HiddenPokemon {
    private final List<PokemonEntity> hidden = new ArrayList<>();
    private final List<PokemonEntity> frozen = new ArrayList<>();

    void hide(PokemonEntity pokemon) {
        if (pokemon.isInvisible()) return;
        pokemon.setInvisible(true);
        hidden.add(pokemon);
        if (pokemon.isNoAi()) return;
        pokemon.setNoAi(true);
        pokemon.getNavigation().stop();
        pokemon.setDeltaMovement(Vec3.ZERO);
        frozen.add(pokemon);
    }

    void showAll() {
        for (PokemonEntity pokemon : hidden) {
            if (!pokemon.isRemoved()) pokemon.setInvisible(false);
        }
        for (PokemonEntity pokemon : frozen) {
            if (!pokemon.isRemoved()) pokemon.setNoAi(false);
        }
        hidden.clear();
        frozen.clear();
    }
}
