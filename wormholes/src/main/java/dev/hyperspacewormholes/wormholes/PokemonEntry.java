package dev.hyperspacewormholes.wormholes;

import com.cobblemon.mod.common.Cobblemon;
import com.cobblemon.mod.common.api.pokemon.*;
import com.cobblemon.mod.common.pokemon.*;
import com.google.common.collect.Lists;
import com.google.gson.*;
import java.util.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.*;
import org.jetbrains.annotations.Nullable;

public record PokemonEntry(String pokemon, double weight, int minLevel, int maxLevel, List<String> party) {
    public static PokemonEntry of(String pokemon) {
        return new PokemonEntry(normalise(pokemon), 1, 0, 0, List.of());
    }

    private static PokemonEntry read(JsonElement element) {
        if (element.isJsonPrimitive()) return of(element.getAsString());
        JsonObject json = element.getAsJsonObject();
        if (!json.has("pokemon")) throw new IllegalArgumentException("no Pokemon");
        int[] levels = readLevels(json);
        JsonArray party = json.has("party") ? json.getAsJsonArray("party") : new JsonArray();
        String pokemon = normalise(json.get("pokemon").getAsString());
        double weight = json.has("weight") ? json.get("weight").getAsDouble() : 1;
        List<String> partyNames = party.asList().stream().map(member -> normalise(member.getAsString())).toList();
        return new PokemonEntry(pokemon, weight, levels[0], levels[1], partyNames);
    }

    // Lowest and highest level, written as 50 or 50-60. Both are 0 if the file doesn't set one
    public static int[] readLevels(JsonObject json) {
        if (!json.has("level")) return new int[]{0, 0};
        String[] level = json.get("level").getAsString().split("-", 2);
        int min = Integer.parseInt(level[0].trim());
        int max = Integer.parseInt(level[level.length - 1].trim());
        if (min < 1 || max < min) throw new IllegalArgumentException("bad level " + min + "-" + max);
        return new int[]{min, max};
    }

    public static void readAll(JsonArray list, Map<String, PokemonEntry> entries, String file) {
        for (JsonElement element : list) {
            try {
                PokemonEntry entry = read(element);
                if (entry.pokemon.isEmpty()) throw new IllegalArgumentException("no Pokemon");
                entries.put(entry.pokemon.replaceFirst("^cobblemon:", ""), entry);
            } catch (RuntimeException e) {
                Wormholes.LOGGER.warn("{}: couldn't read {} ({}), skipping it", file, element, e.getMessage());
            }
        }
    }

    public static List<PokemonEntry> filterUsable(Map<String, PokemonEntry> entries) {
        return entries.values().stream().filter(entry -> entry.weight > 0 && Double.isFinite(entry.weight)).toList();
    }

    public static String normalise(String text) {
        return text.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
    }

    public static @Nullable Species findSpecies(String id) {
        ResourceLocation location = ResourceLocation.tryParse(id.contains(":") ? id : "cobblemon:" + id);
        if (id.isEmpty() || location == null) return null;
        Species species = PokemonSpecies.getByIdentifier(location);
        if (species != null || id.contains(":")) return species;
        return PokemonSpecies.getByName(id);
    }

    private String getSpeciesName() {
        return pokemon.split(" ")[0];
    }

    public String getOptions() {
        return pokemon.contains(" ") ? pokemon.substring(pokemon.indexOf(' ') + 1) : "";
    }

    public @Nullable Species getSpecies() {
        return findSpecies(getSpeciesName());
    }

    public PokemonProperties parseProperties() {
        return parseProperties(getOptions());
    }

    public static PokemonProperties parseProperties(String options) {
        return PokemonProperties.Companion.parse(options);
    }

    public @Nullable FormData findForm(Species species) {
        FormData found = null;
        for (String option : getOptions().split(" ")) {
            for (FormData form : species.getForms()) {
                if (form.getAspects().contains(getAspect(option))) found = form;
            }
        }
        return found;
    }

    private static boolean hasForm(Species species, String aspect) {
        return species.getForms().stream().anyMatch(form -> form.getAspects().contains(aspect));
    }

    private static String getAspect(String option) {
        return option.substring(option.indexOf('=') + 1);
    }

    public int pickLevel(int fallback, RandomSource random) {
        if (!getOptions().isEmpty()) {
            Integer fixedLevel = parseProperties().getLevel();
            if (fixedLevel != null) return fixedLevel;
        }
        if (minLevel <= 0) return fallback;
        return Mth.nextInt(random, minLevel, maxLevel);
    }

    public boolean validate(String file, boolean forSpawning) {
        Species species = getSpecies();
        if (species == null) {
            Wormholes.LOGGER.warn("{}: no Pokemon called {}, skipping \"{}\"", file, getSpeciesName(), pokemon);
            return false;
        }
        List<String> unknownOptions = new ArrayList<>();
        try {
            parseProperties();
            for (String option : getOptions().split(" ")) {
                String withSpecies = "species=" + species.getResourceIdentifier() + " " + option;
                if (option.isEmpty() || option.contains("=") || !parseProperties(withSpecies).getCustomProperties().isEmpty()) continue;
                if (!hasForm(species, option)) {
                    unknownOptions.add(option);
                } else if (forSpawning) {
                    Wormholes.LOGGER.warn("{}: {} doesn't work on its own in \"{}\", write it like in /pokespawn (option={})",
                            file, option, pokemon, option);
                }
            }
        } catch (RuntimeException e) {
            Wormholes.LOGGER.warn("{}: couldn't read \"{}\" ({}), skipping it", file, pokemon, e.getMessage());
            return false;
        }
        if (!unknownOptions.isEmpty()) {
            Wormholes.LOGGER.warn("{}: {} has no form with the aspect {} (in \"{}\")", file,
                    species.getResourceIdentifier().getPath(), String.join(" ", unknownOptions), pokemon);
        }
        return true;
    }

    public boolean isAllowedFor(@Nullable ServerPlayer player) {
        if (party.isEmpty()) return true;
        if (player == null) return false;
        List<Pokemon> partyPokemon = Lists.newArrayList(Cobblemon.INSTANCE.getStorage().getParty(player));
        return party.stream().allMatch(wanted -> partyPokemon.stream().anyMatch(pokemon -> matches(pokemon, wanted)));
    }

    public static boolean matches(Pokemon pokemon, String wanted) {
        PokemonEntry entry = of(wanted);
        if (!entry.isSameSpecies(pokemon)) return false;
        return Arrays.stream(entry.getOptions().split(" ")).filter(option -> !option.isEmpty())
                .filter(option -> !option.contains("=") || hasForm(pokemon.getSpecies(), getAspect(option)))
                .allMatch(option -> pokemon.getAspects().contains(getAspect(option)));
    }

    private boolean isSameSpecies(Pokemon other) {
        ResourceLocation id = other.getSpecies().getResourceIdentifier();
        Species species = getSpecies();
        if (species == null) return getSpeciesName().equals(id.getPath());
        return species.getResourceIdentifier().equals(id);
    }
}
