package dev.hyperspacewormholes.wormholes;

import com.cobblemon.mod.common.Cobblemon;
import com.cobblemon.mod.common.api.pokemon.PokemonProperties;
import com.cobblemon.mod.common.api.pokemon.PokemonSpecies;
import com.cobblemon.mod.common.pokemon.FormData;
import com.cobblemon.mod.common.pokemon.Pokemon;
import com.cobblemon.mod.common.pokemon.Species;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** One Pokemon in a datapack list, with its options. */
public record PokemonEntry(String pokemon, double weight, int minLevel, int maxLevel, List<String> party) {
    public static PokemonEntry of(String pokemon) {
        return new PokemonEntry(clean(pokemon), 1, 0, 0, List.of());
    }

    public static @Nullable PokemonEntry read(JsonElement element) {
        try {
            if (element.isJsonPrimitive()) {
                PokemonEntry entry = of(element.getAsString());
                return entry.pokemon.isEmpty() ? null : entry;
            }
            JsonObject json = element.getAsJsonObject();
            String pokemon = clean(json.get("pokemon").getAsString());
            if (pokemon.isEmpty()) return null;
            double weight = json.has("weight") ? json.get("weight").getAsDouble() : 1;
            int[] levels = levels(json);
            List<String> party = new ArrayList<>();
            if (json.has("party")) {
                for (JsonElement member : json.getAsJsonArray("party")) party.add(clean(member.getAsString()));
            }
            return new PokemonEntry(pokemon, weight, levels[0], levels[1], List.copyOf(party));
        } catch (RuntimeException e) {
            return null;
        }
    }

    public static int[] levels(JsonObject json) {
        if (!json.has("level")) return new int[]{0, 0};
        String level = json.get("level").getAsString().trim();
        int dash = level.indexOf('-');
        int min = Integer.parseInt((dash < 0 ? level : level.substring(0, dash)).trim());
        int max = dash < 0 ? min : Integer.parseInt(level.substring(dash + 1).trim());
        if (min < 1 || max < min) throw new IllegalArgumentException("bad level " + level);
        return new int[]{min, max};
    }

    public static void readAll(JsonArray list, Map<String, PokemonEntry> into, String file) {
        for (JsonElement element : list) {
            PokemonEntry entry = read(element);
            if (entry == null) Wormholes.LOGGER.warn("{}: couldn't read {}, skipping it", file, element);
            else into.put(entry.pokemon.startsWith("cobblemon:") ? entry.pokemon.substring(10) : entry.pokemon, entry);
        }
    }

    public static List<PokemonEntry> weighted(Map<String, PokemonEntry> entries) {
        return entries.values().stream().filter(e -> e.weight > 0 && Double.isFinite(e.weight)).toList();
    }

    public static String clean(String text) {
        return text.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
    }

    public static @Nullable Species find(String id) {
        if (id.isEmpty()) return null;
        try {
            ResourceLocation location = id.contains(":") ? ResourceLocation.tryParse(id)
                    : ResourceLocation.fromNamespaceAndPath("cobblemon", id);
            Species species = location == null ? null : PokemonSpecies.getByIdentifier(location);
            return species != null || id.contains(":") ? species : PokemonSpecies.getByName(id);
        } catch (RuntimeException e) {
            return null;
        }
    }

    public @Nullable Species species() {
        return find(pokemon.split(" ")[0]);
    }

    public String words() {
        int space = pokemon.indexOf(' ');
        return space < 0 ? "" : pokemon.substring(space + 1);
    }

    public @Nullable FormData form(Species species) {
        FormData found = null;
        for (String word : words().split(" ")) {
            for (FormData form : species.getForms()) {
                if (form.getAspects().contains(aspect(word))) found = form;
            }
        }
        return found;
    }

    private static String aspect(String word) {
        return word.substring(word.indexOf('=') + 1);
    }

    public PokemonProperties set() {
        return set(words());
    }

    public static PokemonProperties set(String words) {
        return PokemonProperties.Companion.parse(words);
    }

    public int level(int fallback, RandomSource random) {
        Integer set = words().isEmpty() ? null : set().getLevel();
        if (set != null) return set;
        if (minLevel <= 0) return fallback;
        return maxLevel > minLevel ? minLevel + random.nextInt(maxLevel - minLevel + 1) : minLevel;
    }

    public boolean check(String file, boolean spawns) {
        Species species = species();
        if (species == null) {
            Wormholes.LOGGER.warn("{}: no Pokemon called {}, skipping \"{}\"", file, pokemon.split(" ")[0], pokemon);
            return false;
        }
        if (words().isEmpty()) return true;
        List<String> unknown = new ArrayList<>();
        try {
            set();
            for (String word : words().split(" ")) {
                if (word.contains("=")) continue;
                PokemonProperties properties = set("species=" + species.getResourceIdentifier() + " " + word);
                if (!properties.getCustomProperties().isEmpty()) continue;
                if (species.getForms().stream().noneMatch(form -> form.getAspects().contains(word))) {
                    unknown.add(word);
                } else if (spawns) {
                    Wormholes.LOGGER.warn("{}: {} doesn't work on its own in \"{}\", write it like in /pokespawn (option={})",
                            file, word, pokemon, word);
                }
            }
        } catch (RuntimeException e) {
            Wormholes.LOGGER.warn("{}: couldn't read \"{}\" ({}), skipping it", file, pokemon, e.getMessage());
            return false;
        }
        if (!unknown.isEmpty()) {
            Wormholes.LOGGER.warn("{}: {} has no form with the aspect {} (in \"{}\")", file,
                    species.getResourceIdentifier().getPath(), String.join(" ", unknown), pokemon);
        }
        return true;
    }

    public boolean allows(@Nullable ServerPlayer player) {
        if (party.isEmpty()) return true;
        if (player == null) return false;
        List<Pokemon> playerParty = new ArrayList<>();
        for (Pokemon pokemon : Cobblemon.INSTANCE.getStorage().getParty(player)) playerParty.add(pokemon);
        return party.stream().allMatch(wanted -> playerParty.stream().anyMatch(pokemon -> is(pokemon, wanted)));
    }

    public static boolean is(Pokemon pokemon, String wanted) {
        PokemonEntry entry = of(wanted);
        ResourceLocation id = pokemon.getSpecies().getResourceIdentifier();
        String name = entry.pokemon.split(" ")[0];
        Species species = find(name);
        if (species != null ? !species.getResourceIdentifier().equals(id) : !name.equals(id.getPath())) return false;
        for (String word : entry.words().split(" ")) {
            boolean isAspect = !word.contains("=")
                    || pokemon.getSpecies().getForms().stream().anyMatch(form -> form.getAspects().contains(aspect(word)));
            if (!word.isEmpty() && isAspect && !pokemon.getAspects().contains(aspect(word))) return false;
        }
        return true;
    }
}
