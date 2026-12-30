package dev.hyperspacewormholes.hyperspace;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.cobblemon.mod.common.pokemon.Pokemon;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.*;
import net.minecraft.util.RandomSource;

public class Cries {
    private static final Map<String, String> FORM_ALIASES = Map.ofEntries(
            Map.entry("658.bond", "battle-bond"),
            Map.entry("678.f", "female"),
            Map.entry("718.10-c", "10-power-construct"),
            Map.entry("718.50-c", "power-construct"),
            Map.entry("744.dusk", "own-tempo"),
            Map.entry("876.f", "female"),
            Map.entry("902.f", "female"),
            Map.entry("916.f", "female"),
            Map.entry("1017.wellspring-tera", "wellspring-mask"),
            Map.entry("1017.hearthflame-tera", "hearthflame-mask"),
            Map.entry("1017.cornerstone-tera", "cornerstone-mask"));

    public static void play(PokemonEntity entity) {
        Pokemon pokemon = entity.getPokemon();
        List<String> cries = Minecraft.getInstance().getSoundManager().getAvailableSounds().stream()
                .filter(id -> id.getNamespace().equals(Hyperspace.MOD_ID)).map(ResourceLocation::getPath).toList();
        findCry(cries, pokemon.getSpecies().getNationalPokedexNumber(), pokemon.getForm().getName()).ifPresent(cry -> {
            SoundEvent sound = SoundEvent.createVariableRangeEvent(Hyperspace.id(cry));
            Minecraft.getInstance().getSoundManager().play(new SimpleSoundInstance(sound, SoundSource.NEUTRAL, 0.8f, 1f,
                    RandomSource.create(), entity.getX(), entity.getY(), entity.getZ()));
        });
    }

    private static Optional<String> findCry(List<String> cries, int dex, String formName) {
        String form = formName.toLowerCase(Locale.ROOT).replace(' ', '-').replace('_', '-').replace("'", "").replace("%", "");
        String baseCry = "cry." + dex;
        String formCry = baseCry + "." + FORM_ALIASES.getOrDefault(dex + "." + form, form);
        return cries.stream().filter(formCry::equals).findFirst()
                .or(() -> cries.stream().filter(cry -> cry.startsWith(formCry + "-")).findFirst())
                .or(() -> cries.stream().filter(cry -> cry.startsWith(baseCry + ".") && formCry.startsWith(cry + "-"))
                        .max(Comparator.comparingInt(String::length)))
                .or(() -> cries.stream().filter(baseCry::equals).findFirst());
    }
}
