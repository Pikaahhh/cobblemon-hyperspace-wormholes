package dev.hyperspacewormholes.wormholes.client;

import com.cobblemon.mod.common.pokemon.Pokemon;
import java.util.List;
import java.util.Set;
import org.jetbrains.annotations.Nullable;

// These don't have room for 4 on their back, so everyone hangs off them and each other
public enum ChainedMount {
    LUNALA(10, "head"),
    DAWN_WINGS(14, "head", "bone197"),
    NECROZMA(9, "bone52", "bone100", "bone121", "bone139"),
    ULTRA_NECROZMA(22, "bone19");

    public final float cameraDistance;
    final List<String> bones;

    ChainedMount(float cameraDistance, String... bones) {
        this.cameraDistance = cameraDistance;
        this.bones = List.of(bones);
    }

    public static @Nullable ChainedMount get(Pokemon pokemon) {
        String species = pokemon.getSpecies().getResourceIdentifier().toString();
        if (species.equals("cobblemon:lunala")) return LUNALA;
        if (!species.equals("cobblemon:necrozma")) return null;
        Set<String> aspects = pokemon.getAspects();
        if (aspects.contains("dusk-fusion")) return null;
        if (aspects.contains("dawn-fusion")) return DAWN_WINGS;
        return aspects.contains("ultra-fusion") ? ULTRA_NECROZMA : NECROZMA;
    }
}
