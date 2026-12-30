package dev.hyperspacewormholes.wormholes.ride;

import com.cobblemon.mod.common.Cobblemon;
import com.cobblemon.mod.common.api.pokedex.PokedexEntryProgress;
import com.cobblemon.mod.common.api.pokemon.*;
import com.cobblemon.mod.common.api.types.ElementalType;
import com.cobblemon.mod.common.pokemon.*;
import dev.hyperspacewormholes.wormholes.*;
import dev.hyperspacewormholes.wormholes.modes.HwModes;
import java.lang.reflect.Method;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.*;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import net.minecraft.Util;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.*;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

public final class WormholePokemon {
    static final String ULTRA_BEAST = "ultra_beast";
    private static final Set<String> SPECIAL_LABELS = Set.of("legendary", "mythical", ULTRA_BEAST, "paradox");
    private static final float BASE_ALPHA_CHANCE = 0.02f;
    private static final float ALPHA_BOOST_PER_RING = 1.5f;
    private static final int[] LEVEL_BY_DIFFICULTY = {45, 65, 80};
    private static final int LEGENDARY_LEVEL = 75;
    private static final int GAME_LEVEL = 60;
    private static final int WILDS_LEGEND_RINGS = 3;
    private static final double OWNED_LEGEND_WEIGHT = 0.25;
    private static final Set<String> COSMOG_LINE = Set.of("cosmog", "cosmoem", "solgaleo", "lunala");
    private static final Pattern LEVEL_AND_SHINY = Pattern.compile(" (level|lvl|l|shiny|s)(=\\S*)?(?= |$)");

    private record Candidate(PokemonEntry entry, Species species) {
        String name() {
            return species.getResourceIdentifier().getPath();
        }

        Set<String> getLabels() {
            return getSpeciesLabels(name());
        }

        boolean hasType(String type) {
            FormData form = entry.findForm(species);
            Iterable<ElementalType> types = form == null ? species.getTypes() : form.getTypes();
            for (ElementalType elementalType : types) {
                if (elementalType.getName().equalsIgnoreCase(type)) return true;
            }
            return false;
        }

        String toProperties(int level, boolean shiny) {
            String base = "species=" + species.getResourceIdentifier();
            if (!entry.getOptions().isEmpty()) base += " " + entry.getOptions();
            PokemonProperties parsed = PokemonEntry.parseProperties(base);
            if (parsed.getLevel() != null) level = parsed.getLevel();
            if (parsed.getShiny() != null) shiny = parsed.getShiny();
            return LEVEL_AND_SHINY.matcher(base).replaceAll("") + " level=" + level + " shiny=" + shiny;
        }
    }

    private static List<Candidate> findImplemented(List<PokemonEntry> entries) {
        List<Candidate> candidates = new ArrayList<>();
        for (PokemonEntry entry : entries) {
            Species species = entry.getSpecies();
            if (species != null && species.getImplemented()) candidates.add(new Candidate(entry, species));
        }
        return candidates;
    }

    private static List<Candidate> filterWilds(List<PokemonEntry> entries) {
        return findImplemented(entries).stream()
                .filter(mon -> !COSMOG_LINE.contains(mon.name()) && !mon.name().equals("necrozma"))
                .filter(mon -> !mon.getLabels().contains(ULTRA_BEAST)).toList();
    }

    private static List<Candidate> filterAllowed(List<Candidate> candidates, @Nullable ServerPlayer player) {
        return candidates.stream().filter(mon -> mon.entry.isAllowedFor(player)).toList();
    }

    static <T> @Nullable T pickWeighted(List<T> options, ToDoubleFunction<T> weightOf, DoubleSupplier roll) {
        double total = 0;
        for (T option : options) total += weightOf.applyAsDouble(option);
        if (total <= 0) return null;
        double remaining = roll.getAsDouble() * total;
        T last = null;
        for (T option : options) {
            double weight = weightOf.applyAsDouble(option);
            if (weight <= 0) continue;
            if (remaining < weight) return option;
            remaining -= weight;
            last = option;
        }
        return last;
    }

    public static @Nullable String pickRegularOfType(String type, RandomSource random, @Nullable ServerPlayer player) {
        List<Candidate> wilds = WormholePools.getWilds().stream().flatMap(pool -> filterWilds(pool.pokemon()).stream()).toList();
        List<Candidate> all = filterAllowed(wilds, player);
        List<Candidate> matching = all.stream().filter(mon -> mon.hasType(type)).toList();
        Candidate found = pickWeighted(matching.isEmpty() ? all : matching, mon -> mon.entry.weight(), random::nextDouble);
        if (found == null) return null;
        return found.toProperties(found.entry.pickLevel(GAME_LEVEL, random), WormholeShinies.rollForAnalyser(found.name(), random));
    }

    public static @Nullable String createUltraBeast(String species, RandomSource random) {
        List<Candidate> found = findImplemented(List.of(getEntry(species)));
        if (found.isEmpty()) return null;
        Candidate beast = found.getFirst();
        return beast.toProperties(beast.entry.pickLevel(LEGENDARY_LEVEL, random), WormholeShinies.roll(beast.getLabels(), random));
    }

    private static PokemonEntry getEntry(String species) {
        UltraBeasts.Beast beast = UltraBeasts.getBeast(species);
        if (beast != null) return beast.entry();
        return PokemonEntry.of(species);
    }

    public static @Nullable String pick(WormholeType type, int rings, RandomSource random, @Nullable ServerPlayer player) {
        int level = getUsualLevel(type);
        Candidate found;
        if (type == WormholeType.WHITE) {
            found = pickWeighted(ultraBeasts(), beast -> GameplayConfig.get().getUltraBeastWeight(beast.name()), random::nextDouble);
            level = LEGENDARY_LEVEL;
        } else if (type == WormholeType.GOLD) {
            List<Candidate> legends = filterAllowed(findImplemented(PokemonTags.get(Wormholes.id("legendaries"))), player);
            found = pickWeighted(legends.stream().filter(legend -> !COSMOG_LINE.contains(legend.name())).toList(),
                    legend -> legend.entry.weight(), random::nextDouble);
            level = LEGENDARY_LEVEL;
        } else {
            List<Candidate> regular = findImplemented(PokemonTags.get(Wormholes.id("wormhole_lv" + Math.max(1, type.difficulty()))));
            found = pickWeighted(filterAllowed(regular, player), mon -> mon.entry.weight(), random::nextDouble);
        }
        if (found == null) return null;
        return found.toProperties(found.entry.pickLevel(level, random), WormholeShinies.rollWithRings(found.getLabels(), rings, random));
    }

    static @Nullable String pickFrom(List<PokemonEntry> entries, int rings, RandomSource random, @Nullable ServerPlayer player) {
        Candidate found = pickWeighted(filterAllowed(findImplemented(entries), player), mon -> mon.entry.weight(), random::nextDouble);
        if (found == null) return null;
        return found.toProperties(found.entry.pickLevel(GAME_LEVEL, random), WormholeShinies.rollWithRings(found.getLabels(), rings, random));
    }

    private static int getUsualLevel(WormholeType type) {
        return LEVEL_BY_DIFFICULTY[Math.max(1, type.difficulty()) - 1];
    }

    public static @Nullable String pickForWilds(MinecraftServer server, ResourceKey<Level> world, WormholeType type, int rings,
                                                double lightYears, RandomSource random, @Nullable ServerPlayer player) {
        WormholePools.Pool pool = WormholePools.getPool(world);
        boolean gameColours = WormholeConfig.get().gameWormholeColours;
        int band = WarpTunnel.getBand(lightYears);
        if (server.getGameRules().getBoolean(Wormholes.ENABLE_LEGENDARY_WORMHOLE) && rollLegendary(gameColours, rings, band, random)) {
            List<Candidate> legends = filterAllowed(filterWilds(pool.legendaries()), player).stream()
                    .filter(legend -> HwModes.legendaryAvailable(player, legend.name())).toList();
            if (!legends.isEmpty()) return pickLegend(legends, gameColours, rings, random, player);
        }

        List<Candidate> regular = filterAllowed(filterWilds(pool.pokemon()), player);
        Candidate found = pickWeighted(regular, mon -> mon.entry.weight(), random::nextDouble);
        if (found == null) return pick(type, rings, random, player);
        if (gameColours) {
            int level = found.entry.pickLevel(GAME_LEVEL, random);
            return found.toProperties(level, random.nextDouble() < WormholeShinies.getChance(rings, band));
        }
        int level = found.entry.pickLevel(getUsualLevel(type), random);
        return found.toProperties(level, WormholeShinies.rollWithRings(found.getLabels(), rings, random));
    }

    private static String pickLegend(List<Candidate> legends, boolean gameColours, int rings, RandomSource random,
                                     @Nullable ServerPlayer player) {
        if (!gameColours) {
            Candidate legend = pickWeighted(legends, mon -> mon.entry.weight(), random::nextDouble);
            int level = legend.entry.pickLevel(LEGENDARY_LEVEL, random);
            return legend.toProperties(level, WormholeShinies.rollWithRings(legend.getLabels(), rings, random));
        }

        Set<Candidate> owned = legends.stream().filter(legend -> hasCaught(player, legend)).collect(Collectors.toSet());
        boolean ownsAll = owned.size() == legends.size();
        Candidate legend = pickWeighted(legends, mon ->
                mon.entry.weight() * (owned.contains(mon) && !ownsAll ? OWNED_LEGEND_WEIGHT : 1), random::nextDouble);
        int level = legend.entry.pickLevel(GAME_LEVEL, random);
        return legend.toProperties(level, WormholeShinies.roll(legend.getLabels(), random));
    }

    private static boolean rollLegendary(boolean gameColours, int rings, int band, RandomSource random) {
        double multiplier = GameplayConfig.get().wormholeLegendaryChanceMultiplier;
        if (!gameColours) return rings >= WILDS_LEGEND_RINGS && (multiplier >= 1 || random.nextDouble() < multiplier);
        double chance = switch (rings) {
            case 0 -> 0.03;
            case 1 -> (band + 2) / 100.0;
            case 2 -> (3 * band + 4) / 100.0;
            default -> 1;
        };
        return random.nextDouble() < chance * multiplier;
    }

    public static boolean isLegendOrUltraBeast(String properties) {
        return isSpecial(getLabelsFromProperties(properties));
    }

    public static boolean isUltraBeast(String properties) {
        return getLabelsFromProperties(properties).contains(ULTRA_BEAST);
    }

    public static boolean isImplemented(String species) {
        return !findImplemented(List.of(PokemonEntry.of(species))).isEmpty();
    }

    public static List<String> getSpeciesNames() {
        return PokemonSpecies.getImplemented().stream().map(Species::getResourceIdentifier)
                .map(id -> id.getNamespace().equals("cobblemon") ? id.getPath() : id.toString()).sorted().toList();
    }

    public static List<String> getCategories() {
        List<String> all = new ArrayList<>(List.of("regular", "legendary", "mythical", ULTRA_BEAST, "paradox"));
        all.addAll(WormholeDestinations.getWildsNames());
        return all;
    }

    public static @Nullable String pickForOrder(MinecraftServer server, ResourceKey<Level> world, @Nullable String category,
                                                @Nullable String species, int rings, RandomSource random,
                                                @Nullable ServerPlayer player) {
        double lightYears = WormholeDestinations.VISIT_LIGHT_YEARS;
        ResourceKey<Level> wilds = WormholeDestinations.findWorld(category);
        if (species == null && wilds != null && WormholeDestinations.isWilds(wilds)) {
            return pickForWilds(server, wilds, WormholeType.ofWilds(wilds), rings, lightYears, random, player);
        }

        Candidate found;
        int level = GAME_LEVEL;
        if (species != null) {
            List<Candidate> matching = findImplemented(List.of(getEntry(species)));
            if (matching.isEmpty()) return null;
            found = matching.getFirst();
            level = found.entry.pickLevel(GAME_LEVEL, random);
        } else {
            List<Candidate> matching = findByCategory(world, category);
            if (matching.isEmpty()) return null;
            found = Util.getRandom(matching, random);
        }
        if (isSpecial(found.getLabels())) return found.toProperties(level, WormholeShinies.roll(found.getLabels(), random));
        return found.toProperties(level, random.nextDouble() < WormholeShinies.getChance(rings, WarpTunnel.getBand(lightYears)));
    }

    private static List<Candidate> findByCategory(ResourceKey<Level> world, String category) {
        List<Candidate> candidates = new ArrayList<>();
        if (WormholeDestinations.isWilds(world)) {
            candidates.addAll(filterWilds(WormholePools.getPool(world).pokemon()));
            candidates.addAll(filterWilds(WormholePools.getPool(world).legendaries()));
        }
        candidates.addAll(findImplemented(UltraBeastWorlds.getBeasts(world).stream().map(WormholePokemon::getEntry).toList()));

        Predicate<Candidate> fits = mon -> mon.getLabels().contains(category);
        if (category.equals("regular")) fits = mon -> !isSpecial(mon.getLabels());
        List<Candidate> matching = candidates.stream().filter(fits).toList();
        if (!matching.isEmpty()) return matching;
        List<PokemonEntry> everything = PokemonSpecies.getImplemented().stream()
                .map(species -> PokemonEntry.of(species.getResourceIdentifier().toString())).toList();
        return findImplemented(everything).stream().filter(fits).toList();
    }

    public static List<String> getPossibleUltraBeasts() {
        GameplayConfig config = GameplayConfig.get();
        List<String> names = new ArrayList<>();
        for (UltraBeasts.Beast beast : UltraBeasts.table()) {
            if (beast == UltraBeasts.NECROZMA || !beast.fromWormholes() || !isImplemented(beast.species())) continue;
            if (config.getUltraBeastWeight(beast.name()) <= 0) continue;
            if (Arrays.stream(beast.odds()).anyMatch(weight -> weight > 0)) names.add(beast.name());
        }
        return names;
    }

    public static @Nullable String ultraBeastWorld(int rings, RandomSource random) {
        return ultraBeastWorld(rings, random, beast -> 1);
    }

    public static @Nullable String ultraBeastWorld(int rings, RandomSource random, ToDoubleFunction<String> factor) {
        int tier = Math.min(WarpTunnel.GAME_TOP_RINGS, rings);
        GameplayConfig config = GameplayConfig.get();
        List<UltraBeasts.Beast> beasts = UltraBeasts.table().stream()
                .filter(beast -> beast.fromWormholes() && isImplemented(beast.species())).toList();
        UltraBeasts.Beast found = pickWeighted(beasts, beast -> beast.odds()[tier] * config.getUltraBeastWeight(beast.name())
                * factor.applyAsDouble(beast.name()), random::nextDouble);
        if (found == null) return null;
        Candidate beast = findImplemented(List.of(found.entry())).getFirst();
        return beast.toProperties(beast.entry.pickLevel(GAME_LEVEL, random), WormholeShinies.roll(beast.getLabels(), random));
    }

    private static List<Candidate> ultraBeasts() {
        List<PokemonEntry> entries = new ArrayList<>();
        for (Species species : PokemonSpecies.getSpecies()) {
            String name = species.getResourceIdentifier().getPath();
            UltraBeasts.Beast beast = UltraBeasts.getBeast(name);
            if (!isUltraBeast(species) || UltraBeasts.isDisabled(name)) continue;
            if (beast == null) entries.add(PokemonEntry.of(species.getResourceIdentifier().toString()));
            else if (beast.fromWormholes()) entries.add(beast.entry());
        }
        return findImplemented(entries);
    }

    private static boolean hasCaught(@Nullable ServerPlayer player, Candidate mon) {
        Species species = PokemonEntry.findSpecies(mon.name());
        if (player == null || species == null) return false;
        return Cobblemon.INSTANCE.getPlayerDataManager().getPokedexData(player)
                .getHighestKnowledgeForSpecies(species.getResourceIdentifier()) == PokedexEntryProgress.OWNED;
    }

    public static boolean canBeAlpha(MinecraftServer server, Species species) {
        return server.getGameRules().getBoolean(Wormholes.ENABLE_LEGENDARY_ALPHA)
                || Collections.disjoint(species.getLabels(), Set.of("legendary", "mythical"));
    }

    public static float getAlphaChance(int rings) {
        return BASE_ALPHA_CHANCE * (1 + ALPHA_BOOST_PER_RING * rings);
    }

    public static void ensureAverageSize(Pokemon pokemon) {
        float min = Cobblemon.config.getPokemonIntrinsicSizeMin();
        float max = Cobblemon.config.getPokemonIntrinsicSizeMax();
        // The smallest size that isn't in the two lowest size categories
        float average = min + (max - min) * 2 / PokemonSizeCategory.values().length;
        if (max <= min || pokemon.getScaleModifier() >= average) return;
        float scale = average + ThreadLocalRandom.current().nextFloat() * (max - average);
        pokemon.setScaleModifier(scale);
        // Cobblemon has no public way to set this
        try {
            Method setIntrinsic = Pokemon.class.getDeclaredMethod("setIntrinsicScale", float.class);
            setIntrinsic.setAccessible(true);
            setIntrinsic.invoke(pokemon, scale);
        } catch (ReflectiveOperationException | RuntimeException e) {
            Wormholes.LOGGER.debug("Couldn't set intrinsic scale", e);
        }
    }

    public static boolean isUltraBeast(Species species) {
        return species.getLabels().contains(ULTRA_BEAST) || UltraBeasts.isListed(species.getResourceIdentifier().getPath());
    }

    static boolean isSpecial(Set<String> labels) {
        return !Collections.disjoint(labels, SPECIAL_LABELS);
    }

    private static Set<String> getLabelsFromProperties(String properties) {
        for (String part : properties.trim().split("\\s+")) {
            if (part.startsWith("species=")) return getSpeciesLabels(part.substring("species=".length()));
        }
        return Set.of();
    }

    static Set<String> getSpeciesLabels(String name) {
        Species species = PokemonEntry.findSpecies(name);
        if (species == null) return Set.of();
        Set<String> labels = new HashSet<>(species.getLabels());
        if (isUltraBeast(species)) labels.add(ULTRA_BEAST);
        return labels;
    }
}
