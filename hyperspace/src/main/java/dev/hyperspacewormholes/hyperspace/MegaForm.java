package dev.hyperspacewormholes.hyperspace;

import com.cobblemon.mod.common.api.pokemon.PokemonSpecies;
import com.cobblemon.mod.common.pokemon.*;
import com.google.gson.*;
import java.io.Reader;
import java.util.*;
import net.minecraft.server.packs.resources.*;

public record MegaForm(Species species, FormData form, String aspect) {
    // The Mega mods don't have a file for these but they're always allowed
    private static final String EXTRA_MEGA = "rayquaza mega";
    private static final String MEGA = "mega";
    static final String MEGA_CONDITION = "mega_evolution=";

    private static Set<String> allowedMegas = Set.of();

    public static List<MegaForm> getAll() {
        List<MegaForm> megas = new ArrayList<>();
        for (Species species : PokemonSpecies.getImplemented()) {
            for (FormData form : species.getForms()) {
                for (String aspect : form.getAspects()) {
                    if (!aspect.startsWith(MEGA)) continue;
                    MegaForm mega = new MegaForm(species, form, aspect);
                    if (allowedMegas.isEmpty() || allowedMegas.contains(mega.getSpeciesName() + " " + aspect)) megas.add(mega);
                }
            }
        }
        return megas;
    }

    public static List<MegaForm> find(String name) {
        return getAll().stream().filter(mega -> mega.getName().equals(name) || mega.getSpeciesName().equals(name)).toList();
    }

    static void loadAllowed(ResourceManager resources) {
        Set<String> found = new HashSet<>();
        resources.listResourceStacks("mega_showdown/mega", path -> path.getPath().endsWith(".json")).forEach((path, files) -> {
            List<Resource> fromMegaMods = files.stream()
                    .filter(file -> file.sourcePackId().contains("mega_showdown") || file.sourcePackId().contains("zamega")).toList();
            if (fromMegaMods.isEmpty()) return;
            try (Reader reader = fromMegaMods.getLast().openAsReader()) {
                addMegas(JsonParser.parseReader(reader).getAsJsonObject(), found);
            } catch (Exception e) {
                Hyperspace.LOGGER.warn("Couldn't read mega file {}", path, e);
            }
        });
        if (found.isEmpty()) Hyperspace.LOGGER.warn("No Mega Showdown or ZA Mega mega files found, Hyperspace Megas aren't filtered");
        else found.add(EXTRA_MEGA);
        allowedMegas = found;
    }

    private static void addMegas(JsonObject file, Set<String> found) {
        for (JsonElement element : file.getAsJsonObject("aspect_conditions").getAsJsonObject("apply").getAsJsonArray("aspects")) {
            String aspect = element.getAsString();
            if (!aspect.startsWith(MEGA_CONDITION)) continue;
            for (JsonElement name : file.getAsJsonArray("pokemons")) {
                String species = name.getAsString().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
                found.add(species + " " + aspect.substring(MEGA_CONDITION.length()));
            }
        }
    }

    String getSpeciesName() {
        return species.getResourceIdentifier().getPath();
    }

    public String getName() {
        return getSpeciesName() + aspect.substring(MEGA.length());
    }
}
