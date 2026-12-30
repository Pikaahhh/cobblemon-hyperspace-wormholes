package dev.hyperspacewormholes.hyperspace;

import com.cobblemon.mod.common.api.pokemon.PokemonSpecies;
import com.cobblemon.mod.common.api.types.ElementalType;
import com.cobblemon.mod.common.pokemon.Species;
import com.google.common.collect.Streams;
import com.mojang.brigadier.suggestion.*;
import dev.hyperspacewormholes.hyperspace.Distortions.Distortion;
import dev.hyperspacewormholes.wormholes.boss.BossDefs;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.stream.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

class DistortionOptions {
    private static final List<String> SUGGESTED = List.of("type=", "star=", "legendary=", "megaPokemon=", "boss=");
    private static final Set<String> OPTION_NAMES = Set.of("type", "star", "legendary", "megapokemon", "boss");
    private static final Map<String, String> ALIASES = Map.of("types", "type", "stars", "star");
    private static final String HOOPA_BOSS = "hoopa_unbound";

    private final Map<String, String> values = new HashMap<>();

    DistortionOptions(String text) {
        for (String option : text.toLowerCase(Locale.ROOT).trim().split("\\s+")) {
            if (option.isEmpty()) continue;
            String[] parts = option.split("=", 2);
            String name = ALIASES.getOrDefault(parts[0], parts[0]);
            String value = parts.length > 1 ? parts[1] : "";
            values.merge(name, value, (before, added) -> name.equals("type") ? before + "," + added : added);
        }
    }

    @Nullable String findProblem(ServerPlayer player) {
        if (!OPTION_NAMES.containsAll(values.keySet())) {
            return "That option does not exist. Use type=, star=, legendary=, megaPokemon= or boss=.";
        }
        if (values.containsKey("boss") && values.size() > 1) {
            return "Distortions with a boss specified cannot use any other arguments.";
        }
        if (Stream.of("type", "legendary", "megapokemon").filter(values::containsKey).count() > 1) {
            return "Distortions can only use one of type/s, legendary or megaPokemon.";
        }
        if (!player.level().dimension().equals(Level.OVERWORLD)) return "Distortions can only be created in the Overworld.";
        if (values.containsKey("star")) {
            int stars = parseNumber(values.get("star"));
            if (stars < 1 || stars > 5) return "Star rank must be a number from 1 to 5.";
        }

        if (values.containsKey("type")) return findTypeProblem(parseTypes(values.get("type")));
        if (values.containsKey("legendary")) return findLegendaryProblem(values.get("legendary"));
        if (values.containsKey("megapokemon")) return findMegaProblem(values.get("megapokemon"));
        if (values.containsKey("boss")) return findBossProblem(values.get("boss"));
        return null;
    }

    private static @Nullable String findTypeProblem(List<String> types) {
        if (types.isEmpty() || !DonutBerries.TYPES.containsAll(types)) {
            return "The type/s provided do not exist or aren't spelt correctly.";
        }
        if (types.size() > 3) return "Distortions can only have up to 3 types.";
        return null;
    }

    private static @Nullable String findLegendaryProblem(String legendary) {
        if (legendary.equals(DonutBoosts.RANDOM)) return null;
        Species species = findSpecies(legendary);
        if (species == null) return "The Pokemon provided does not exist or isn't spelt correctly.";
        if (!LegendaryPool.canBeBoss(species)) return "Distortions with a Pokemon specified can only use Legendary Pokemon.";
        return null;
    }

    private static @Nullable String findMegaProblem(String mega) {
        if (mega.equals(DonutBoosts.RANDOM) || !MegaForm.find(mega).isEmpty()) return null;
        String species = mega.split("_")[0];
        if (findSpecies(species) == null) return "The Pokemon provided does not exist or isn't spelt correctly.";
        return "The Pokemon provided does not have a Mega Evolution.";
    }

    private static @Nullable String findBossProblem(String boss) {
        if (boss.equals(HOOPA_BOSS)) return null;
        if (BossDefs.find(boss) != null) return "That boss cannot be reached through a distortion.";
        return "The boss provided does not exist or isn't spelt correctly.";
    }

    @Nullable Distortion place(ServerPlayer player) {
        int stars = parseNumber(values.getOrDefault("star", "0"));
        return Distortions.place(player, stars, chooseTypes(), values.get("legendary"), values.get("megapokemon"), values.containsKey("boss"));
    }

    private List<String> chooseTypes() {
        if (values.containsKey("type")) return parseTypes(values.get("type"));
        String legendary = values.get("legendary");
        if (legendary != null && !legendary.equals(DonutBoosts.RANDOM)) return getTypes(findSpecies(legendary).getTypes());
        String mega = values.get("megapokemon");
        if (mega != null && !mega.equals(DonutBoosts.RANDOM)) {
            return getTypes(MegaForm.find(mega).getFirst().form().getTypes());
        }
        return List.of();
    }

    private static int parseNumber(String value) {
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private static List<String> parseTypes(String value) {
        return Stream.of(value.split("[,/]+")).distinct().toList();
    }

    // Cobblemon throws on names with symbols
    private static @Nullable Species findSpecies(String name) {
        try {
            return PokemonSpecies.getByName(name);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static List<String> getTypes(Iterable<ElementalType> types) {
        return Streams.stream(types).map(type -> type.getName().toLowerCase(Locale.ROOT)).filter(DonutBerries.TYPES::contains)
                .collect(Collectors.toCollection(ArrayList::new));
    }

    static CompletableFuture<Suggestions> suggest(SuggestionsBuilder builder) {
        String input = builder.getRemaining();
        int start = input.lastIndexOf(' ') + 1;
        String before = input.substring(0, start);
        String last = input.substring(start);
        SuggestionsBuilder suggestions = builder.createOffset(builder.getStart() + start);

        int equals = last.indexOf('=');
        if (equals < 0) {
            for (String option : SUGGESTED) {
                if (option.startsWith(last) && canSuggest(option, before)) suggestions.suggest(option);
            }
            return suggestions.buildFuture();
        }

        String option = last.substring(0, equals);
        int valueStart = equals + 1;
        if (option.startsWith("type")) valueStart = Math.max(last.lastIndexOf(','), equals) + 1;
        String typed = option.equals("star") ? "" : last.substring(valueStart).toLowerCase(Locale.ROOT);
        for (String value : getSuggestedValues(option)) {
            if (value.startsWith(typed)) suggestions.suggest(last.substring(0, valueStart) + value);
        }
        return suggestions.buildFuture();
    }

    private static boolean canSuggest(String option, String before) {
        if (before.contains(option) || before.contains("boss=")) return false;
        boolean pokemonChosen = before.contains("type") || before.contains("legendary=") || before.contains("megaPokemon=");
        return switch (option) {
            case "boss=" -> before.isEmpty();
            case "type=", "legendary=", "megaPokemon=" -> !pokemonChosen;
            default -> true;
        };
    }

    private static List<String> getSuggestedValues(String option) {
        return switch (option) {
            case "type", "types" -> DonutBerries.TYPES;
            case "star" -> List.of("1", "2", "3", "4", "5");
            case "boss" -> List.of(HOOPA_BOSS);
            case "legendary" -> Stream.concat(Stream.of(DonutBoosts.RANDOM), LegendaryPool.getAll().stream()
                    .map(legend -> legend.species().getResourceIdentifier().getPath())).distinct().toList();
            case "megaPokemon", "mega" -> Stream.concat(Stream.of(DonutBoosts.RANDOM), MegaForm.getAll().stream()
                    .flatMap(mega -> Stream.of(mega.getSpeciesName(), mega.getName()))).distinct().toList();
            default -> List.of();
        };
    }
}
