package dev.hyperspacewormholes.hyperspace;

import com.cobblemon.mod.common.api.pokemon.PokemonSpecies;
import com.cobblemon.mod.common.api.pokemon.evolution.Evolution;
import com.cobblemon.mod.common.pokemon.Species;
import java.util.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

class SpawnTiers {
    static int getTier(int stars) {
        return Mth.clamp(stars - 1, 0, 2);
    }

    static boolean fits(Species species, int tier) {
        if (isBaby(species)) return false;
        if (tier == 2) return !canEvolve(species);
        int stage = getStage(species);
        if (stage == tier) return true;
        return tier == 1 && stage == 0 && !canEvolve(species);
    }

    static boolean isBaby(Species species) {
        return species.getLabels().contains("baby");
    }

    private static int getStage(Species species) {
        List<Species> chain = new ArrayList<>(List.of(species));
        while (chain.getLast().getPreEvolution() != null) {
            Species preEvolution = chain.getLast().getPreEvolution().getSpecies();
            if (!preEvolution.getImplemented() || isBaby(preEvolution) || chain.contains(preEvolution)) break;
            chain.add(preEvolution);
        }
        return chain.size() - 1;
    }

    private static boolean canEvolve(Species species) {
        for (Evolution evolution : species.getEvolutions()) {
            String name = evolution.getResult().getSpecies();
            if (name == null) continue;
            Species next;
            if (name.contains(":")) next = PokemonSpecies.getByIdentifier(ResourceLocation.parse(name));
            else next = PokemonSpecies.getByName(name.toLowerCase(Locale.ROOT));
            if (next != null && next.getImplemented()) return true;
        }
        return false;
    }
}
