package dev.hyperspacewormholes.wormholes.ride;

import com.cobblemon.mod.common.Cobblemon;
import com.cobblemon.mod.common.api.pokedex.PokedexEntryProgress;
import com.cobblemon.mod.common.api.pokemon.PokemonProperties;
import com.cobblemon.mod.common.api.pokemon.PokemonSpecies;
import com.cobblemon.mod.common.api.types.ElementalType;
import com.cobblemon.mod.common.pokemon.FormData;
import com.cobblemon.mod.common.pokemon.Pokemon;
import com.cobblemon.mod.common.pokemon.PokemonSizeCategory;
import com.cobblemon.mod.common.pokemon.Species;
import dev.hyperspacewormholes.wormholes.GameplayConfig;
import dev.hyperspacewormholes.wormholes.PokemonEntry;
import dev.hyperspacewormholes.wormholes.PokemonTags;
import dev.hyperspacewormholes.wormholes.WormholeConfig;
import dev.hyperspacewormholes.wormholes.Wormholes;
import dev.hyperspacewormholes.wormholes.modes.HwModes;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.ToDoubleFunction;
import java.util.regex.Pattern;

/** Picks the Pokemon past each wormhole from its colour, rings and distance. */
public final class WormholePokemon {
    public static final List<String> CATEGORIES = List.of("regular", "legendary", "mythical", "ultra_beast", "paradox");
    private static final String ULTRA_BEAST = "ultra_beast";
    private static final Set<String> SPECIAL = Set.of("legendary", "mythical", ULTRA_BEAST, "paradox");
    private static final int SHINY_BOOST_PER_RING = 3;
    private static final double[] GAME_TOP_PERCENT = {1, 10, 19, 36};
    private static final float ALPHA_BASE = 0.02f;
    private static final float ALPHA_BOOST_PER_RING = 1.5f;
    private static final int[] LEVELS = {45, 65, 80};
    private static final int LEGENDARY_LEVEL = 75;
    private static final int GAME_LEVEL = 60;
    private static final int WILDS_LEGEND_RINGS = 3;
    private static final double OWNED_LEGEND_WEIGHT = 0.25;
    private static final double VISIT_LIGHT_YEARS = 5_000;
    private static final Set<String> CLONED_LEGENDS = Set.of("cosmog", "cosmoem", "solgaleo", "lunala");

    private static final Pattern LEVEL_AND_SHINY = Pattern.compile(" (level|lvl|l|shiny|s)(=\\S*)?(?= |$)");

    private record Candidate(String properties, List<String> types) {}

    private record Pooled(Candidate candidate, PokemonEntry entry) {}

    private WormholePokemon() {}

    public static @Nullable String regularOfType(String type, RandomSource random, @Nullable ServerPlayer player) {
        String wanted = type.toLowerCase(Locale.ROOT);
        List<Pooled> all = new ArrayList<>();
        for (WormholePools.Pool pool : WormholePools.wilds()) all.addAll(regulars(pool, player));
        List<Pooled> matching = all.stream().filter(p -> p.candidate().types().contains(wanted)).toList();
        List<Pooled> pool = matching.isEmpty() ? all : matching;
        if (pool.isEmpty()) return null;
        Pooled chosen = weighted(pool, null, random);
        int level = chosen.entry().level(GAME_LEVEL, random);
        return withLevelAndShiny(chosen.candidate(), level, analyserShiny(speciesOf(chosen.candidate()), random));
    }

    public static @Nullable String ultraBeastNamed(String species, RandomSource random) {
        PokemonEntry entry = entryOf(species);
        Candidate chosen = candidate(entry);
        return chosen == null ? null : withLevelAndShiny(chosen, entry.level(LEGENDARY_LEVEL, random), wildShiny(chosen, random));
    }

    private static PokemonEntry entryOf(String species) {
        UltraBeasts.Beast beast = species.contains(" ") ? null : UltraBeasts.named(species);
        return beast != null ? beast.entry() : PokemonEntry.of(species);
    }

    private static String withLevelAndShiny(Candidate candidate, int level, boolean shiny) {
        PokemonProperties set = PokemonEntry.set(candidate.properties());
        return LEVEL_AND_SHINY.matcher(candidate.properties()).replaceAll("")
                + " level=" + (set.getLevel() != null ? set.getLevel() : level)
                + " shiny=" + (set.getShiny() != null ? set.getShiny() : shiny);
    }

    private static boolean wildShiny(Candidate candidate, RandomSource random) {
        return random.nextFloat() < 1 / shinyRate(find(speciesOf(candidate)));
    }

    private static float shinyRate(@Nullable Species species) {
        Set<String> labels = labels(species);
        GameplayConfig config = GameplayConfig.get();
        if (labels.contains(ULTRA_BEAST)) return GameplayConfig.specialShinyRate(config.wormholeUltraBeastShinyOneIn);
        if (labels.stream().anyMatch(SPECIAL::contains)) return GameplayConfig.specialShinyRate(config.wormholeLegendaryShinyOneIn);
        return GameplayConfig.specialShinyRate(0);
    }

    static boolean analyserShiny(String name, RandomSource random) {
        Species species = find(name);
        boolean special = labels(species).stream().anyMatch(SPECIAL::contains);
        return random.nextDouble() < (special ? 1 / shinyRate(species) : shinyChance(0, 1));
    }

    public static @Nullable String pick(WormholeType type, int rings, RandomSource random, @Nullable ServerPlayer player) {
        if (type == WormholeType.WHITE) {
            Candidate beast = byUltraBeastWeight(ultraBeasts(), random);
            if (beast == null) return null;
            int level = entryOf(speciesOf(beast)).level(LEGENDARY_LEVEL, random);
            return withLevelAndShiny(beast, level, ringShiny(beast, rings, random));
        }
        int difficulty = Math.max(1, type.difficulty());
        boolean gold = type == WormholeType.GOLD;
        List<Pooled> pool = tagged(gold ? "legendaries" : "wormhole_lv" + difficulty, player);
        if (gold) pool = pool.stream().filter(p -> !CLONED_LEGENDS.contains(speciesOf(p.candidate()))).toList();
        if (pool.isEmpty()) return null;
        Pooled chosen = weighted(pool, null, random);
        int level = chosen.entry().level(gold ? LEGENDARY_LEVEL : LEVELS[difficulty - 1], random);
        return withLevelAndShiny(chosen.candidate(), level, ringShiny(chosen.candidate(), rings, random));
    }

    public static @Nullable String wilds(MinecraftServer server, ResourceKey<Level> world, WormholeType type, int rings,
                                         double lightYears, RandomSource random, @Nullable ServerPlayer player) {
        WormholePools.Pool pool = WormholePools.of(world);
        boolean game = WormholeConfig.get().gameWormholeColours;
        int band = WarpTunnel.band(lightYears);
        double multiplier = GameplayConfig.get().wormholeLegendaryChanceMultiplier;
        boolean legend = server.getGameRules().getBoolean(Wormholes.ENABLE_LEGENDARY_WORMHOLE)
                && rollsLegend(game, rings, band, multiplier, random);
        List<Pooled> legends = List.of();
        if (legend) {
            legends = pooled(pool.legendaries()).stream().filter(p -> p.entry().allows(player)
                    && HwModes.legendaryAvailable(player, speciesOf(p.candidate()))).toList();
        }
        List<Pooled> found = legends.isEmpty() ? regulars(pool, player) : legends;
        if (found.isEmpty()) return pick(type, rings, random, player);
        Pooled chosen = weighted(found, !legends.isEmpty() && game ? player : null, random);
        if (game) {
            int level = chosen.entry().level(GAME_LEVEL, random);
            boolean shiny = legends.isEmpty() ? random.nextDouble() < shinyChance(rings, band)
                    : wildShiny(chosen.candidate(), random);
            return withLevelAndShiny(chosen.candidate(), level, shiny);
        }
        int level = !legends.isEmpty() ? LEGENDARY_LEVEL : LEVELS[Math.max(1, type.difficulty()) - 1];
        return withLevelAndShiny(chosen.candidate(), chosen.entry().level(level, random), ringShiny(chosen.candidate(), rings, random));
    }

    private static boolean rollsLegend(boolean game, int rings, int band, double multiplier, RandomSource random) {
        if (game) return random.nextDouble() < legendChance(rings, band) * multiplier;
        return rings >= WILDS_LEGEND_RINGS && (multiplier >= 1 || random.nextDouble() < multiplier);
    }

    private static List<Pooled> regulars(WormholePools.Pool pool, @Nullable ServerPlayer player) {
        return pooled(pool.pokemon()).stream().filter(p -> p.entry().allows(player)).toList();
    }

    private static List<Pooled> pooled(List<PokemonEntry> entries) {
        List<Pooled> found = new ArrayList<>();
        for (PokemonEntry entry : entries) {
            Candidate candidate = candidate(entry);
            if (candidate == null || isExcluded(candidate)) continue;
            found.add(new Pooled(candidate, entry));
        }
        return found;
    }

    public static boolean isLegendOrUltraBeast(String properties) {
        return labels(speciesIn(properties)).stream().anyMatch(SPECIAL::contains);
    }

    public static boolean isUltraBeast(String properties) {
        Species species = speciesIn(properties);
        return species != null && isUltraBeast(species);
    }

    private static @Nullable Species speciesIn(String properties) {
        for (String part : properties.trim().split("\\s+")) {
            if (part.startsWith("species=")) return find(part.substring("species=".length()));
        }
        return null;
    }

    private static boolean isExcluded(Candidate candidate) {
        String name = speciesOf(candidate);
        if (CLONED_LEGENDS.contains(name) || name.equals("necrozma")) return true;
        Species species = find(name);
        return species != null && isUltraBeast(species);
    }

    private static Pooled weighted(List<Pooled> pool, @Nullable ServerPlayer player, RandomSource random) {
        double[] weights = new double[pool.size()];
        double total = 0;
        boolean ownsAll = player != null && pool.stream().allMatch(p -> owns(player, p.candidate()));
        for (int i = 0; i < weights.length; i++) {
            boolean owned = player != null && !ownsAll && owns(player, pool.get(i).candidate());
            weights[i] = pool.get(i).entry().weight() * (owned ? OWNED_LEGEND_WEIGHT : 1);
            total += weights[i];
        }
        double roll = random.nextDouble() * total;
        int i = 0;
        while (i < weights.length - 1 && roll >= weights[i]) {
            roll -= weights[i];
            i++;
        }
        return pool.get(i);
    }

    public static boolean known(String species) {
        return candidate(PokemonEntry.of(species)) != null;
    }

    public static List<String> speciesNames() {
        return PokemonSpecies.getImplemented().stream().map(Species::getResourceIdentifier)
                .map(id -> id.getNamespace().equals("cobblemon") ? id.getPath() : id.toString()).sorted().toList();
    }

    public static List<String> categories() {
        List<String> all = new ArrayList<>(CATEGORIES);
        all.addAll(WormholeDestinations.wildsNames());
        return all;
    }

    public static @Nullable String chosen(MinecraftServer server, ResourceKey<Level> world, @Nullable String category,
                                          @Nullable String species, int rings, RandomSource random, @Nullable ServerPlayer player) {
        ResourceKey<Level> poolOf = species == null ? WormholeDestinations.named(category) : null;
        if (poolOf != null && WormholeDestinations.isWilds(poolOf)) {
            return wilds(server, poolOf, WormholeDestinations.colourOf(poolOf), rings, VISIT_LIGHT_YEARS, random, player);
        }
        PokemonEntry entry = species != null ? entryOf(species) : null;
        Candidate chosen = entry != null ? candidate(entry) : null;
        if (species == null && category != null) {
            List<Candidate> here = new ArrayList<>();
            if (WormholeDestinations.isWilds(world)) {
                WormholePools.Pool pool = WormholePools.of(world);
                for (Pooled p : pooled(pool.pokemon())) here.add(p.candidate());
                for (Pooled p : pooled(pool.legendaries())) here.add(p.candidate());
            }
            for (String beast : UltraBeastWorlds.beastsOf(world)) {
                Candidate own = candidate(entryOf(beast));
                if (own != null) here.add(own);
            }
            List<Candidate> fits = here.stream().filter(candidate -> fitsCategory(candidate, category)).toList();
            if (fits.isEmpty()) {
                fits = new ArrayList<>();
                for (Species implemented : PokemonSpecies.getImplemented()) {
                    Candidate candidate = candidate(PokemonEntry.of(implemented.getResourceIdentifier().toString()));
                    if (candidate != null && fitsCategory(candidate, category)) fits.add(candidate);
                }
            }
            if (!fits.isEmpty()) chosen = fits.get(random.nextInt(fits.size()));
        }
        if (chosen == null) return null;
        int level = entry != null ? entry.level(GAME_LEVEL, random) : GAME_LEVEL;
        boolean shiny = fitsCategory(chosen, "regular") ? random.nextDouble() < shinyChance(rings, WarpTunnel.band(VISIT_LIGHT_YEARS))
                : wildShiny(chosen, random);
        return withLevelAndShiny(chosen, level, shiny);
    }

    private static boolean fitsCategory(Candidate candidate, String category) {
        Set<String> labels = labels(find(speciesOf(candidate)));
        return category.equals("regular") ? labels.stream().noneMatch(SPECIAL::contains) : labels.contains(category);
    }

    public static @Nullable String ultraBeastWorld(int rings, RandomSource random) {
        return ultraBeastWorld(rings, random, species -> 1);
    }

    public static List<String> ultraBeastWorldSpecies() {
        List<String> out = new ArrayList<>();
        GameplayConfig config = GameplayConfig.get();
        for (UltraBeasts.Beast beast : UltraBeasts.table()) {
            if (beast == UltraBeasts.NECROZMA || !beast.fromWormholes() || candidate(beast.entry()) == null
                    || config.ultraBeastWeight(beast.name()) <= 0) continue;
            if (Arrays.stream(beast.odds()).anyMatch(weight -> weight > 0)) out.add(beast.name());
        }
        return out;
    }

    public static @Nullable String ultraBeastWorld(int rings, RandomSource random, ToDoubleFunction<String> factor) {
        int tier = Math.min(WarpTunnel.GAME_TOP_RINGS, rings);
        List<Pooled> found = new ArrayList<>();
        List<Double> weights = new ArrayList<>();
        double total = 0;
        GameplayConfig config = GameplayConfig.get();
        for (UltraBeasts.Beast beast : UltraBeasts.table()) {
            if (!beast.fromWormholes()) continue;
            Candidate candidate = candidate(beast.entry());
            double weight = beast.odds()[tier] * config.ultraBeastWeight(beast.name()) * factor.applyAsDouble(beast.name());
            if (candidate == null || weight <= 0) continue;
            found.add(new Pooled(candidate, beast.entry()));
            weights.add(weight);
            total += weight;
        }
        if (total <= 0) return null;
        double roll = random.nextDouble() * total;
        int i = 0;
        while (i < weights.size() - 1 && roll >= weights.get(i)) {
            roll -= weights.get(i);
            i++;
        }
        Pooled beast = found.get(i);
        return withLevelAndShiny(beast.candidate(), beast.entry().level(GAME_LEVEL, random), wildShiny(beast.candidate(), random));
    }

    private static @Nullable Candidate byUltraBeastWeight(List<Candidate> pool, RandomSource random) {
        GameplayConfig config = GameplayConfig.get();
        double total = 0;
        for (Candidate candidate : pool) total += config.ultraBeastWeight(speciesOf(candidate));
        if (total <= 0) return null;
        double roll = random.nextDouble() * total;
        for (Candidate candidate : pool) {
            double weight = config.ultraBeastWeight(speciesOf(candidate));
            if (weight <= 0) continue;
            if (roll < weight) return candidate;
            roll -= weight;
        }
        for (int i = pool.size() - 1; i >= 0; i--) {
            if (config.ultraBeastWeight(speciesOf(pool.get(i))) > 0) return pool.get(i);
        }
        return null;
    }

    private static double legendChance(int rings, int band) {
        return switch (rings) {
            case 0 -> 0.03;
            case 1 -> (band + 2) / 100.0;
            case 2 -> (3 * band + 4) / 100.0;
            default -> 1;
        };
    }

    private static double shinyChance(int rings, int band) {
        GameplayConfig.ShinyOdds odds = GameplayConfig.get().wormholeShinyOneIn;
        int tier = Math.min(rings, GAME_TOP_PERCENT.length - 1);
        double none = odds.chance(0);
        if (tier == 0) return none;
        double percent = switch (tier) {
            case 1 -> band;
            case 2 -> 2 * band - 1;
            default -> 4 * band - 4;
        };
        double share = (Math.max(1, percent) - 1) / (GAME_TOP_PERCENT[tier] - 1);
        return Math.max(0, Math.min(1, none + (odds.chance(tier) - none) * share));
    }

    private static boolean owns(@Nullable ServerPlayer player, Candidate candidate) {
        Species species = player == null ? null : find(speciesOf(candidate));
        return species != null && Cobblemon.INSTANCE.getPlayerDataManager().getPokedexData(player)
                .getHighestKnowledgeForSpecies(species.getResourceIdentifier()) == PokedexEntryProgress.OWNED;
    }

    private static boolean ringShiny(Candidate candidate, int rings, RandomSource random) {
        float shinyRate = shinyRate(find(speciesOf(candidate)));
        double base = GameplayConfig.get().wormholeShinyOneIn.chance(0) * 100;
        return random.nextFloat() < (base + SHINY_BOOST_PER_RING * Math.min(rings, WarpTunnel.GAME_TOP_RINGS)) / shinyRate;
    }

    public static boolean mayBeAlpha(@Nullable MinecraftServer server, Species species) {
        if (server == null || server.getGameRules().getBoolean(Wormholes.ENABLE_LEGENDARY_ALPHA)) return true;
        return species.getLabels().stream().noneMatch(label -> label.equals("legendary") || label.equals("mythical"));
    }

    public static float alphaChance(int rings) {
        return ALPHA_BASE * (1 + ALPHA_BOOST_PER_RING * rings);
    }

    public static void atLeastAverageSize(Pokemon pokemon) {
        float min = Cobblemon.config.getPokemonIntrinsicSizeMin();
        float max = Cobblemon.config.getPokemonIntrinsicSizeMax();
        if (max <= min) return;
        float average = min + (max - min) * 2 / PokemonSizeCategory.values().length;
        if (pokemon.getScaleModifier() >= average) return;
        float scale = average + ThreadLocalRandom.current().nextFloat() * (max - average);
        pokemon.setScaleModifier(scale);
        try {
            Method setIntrinsic = Pokemon.class.getDeclaredMethod("setIntrinsicScale", float.class);
            setIntrinsic.setAccessible(true);
            setIntrinsic.invoke(pokemon, scale);
        } catch (ReflectiveOperationException | RuntimeException e) {
            Wormholes.LOGGER.debug("Couldn't set intrinsic scale", e);
        }
    }

    private static String speciesOf(Candidate candidate) {
        return candidate.properties().substring(candidate.properties().indexOf(':') + 1).split(" ")[0];
    }

    private static List<Candidate> ultraBeasts() {
        List<Candidate> pool = new ArrayList<>();
        for (Species species : PokemonSpecies.getSpecies()) {
            String name = species.getResourceIdentifier().getPath();
            UltraBeasts.Beast beast = UltraBeasts.named(name);
            if (!species.getImplemented() || !isUltraBeast(species) || UltraBeasts.disabled(name)) continue;
            if (beast != null && !beast.fromWormholes()) continue;
            Candidate candidate = candidate(beast != null ? beast.entry() : PokemonEntry.of(species.getResourceIdentifier().toString()));
            if (candidate != null) pool.add(candidate);
        }
        return pool;
    }

    public static boolean isUltraBeast(Species species) {
        return species.getLabels().contains(ULTRA_BEAST) || UltraBeasts.listed(species.getResourceIdentifier().getPath());
    }

    private static Set<String> labels(@Nullable Species species) {
        if (species == null) return Set.of();
        Set<String> labels = species.getLabels();
        if (labels.contains(ULTRA_BEAST) || !isUltraBeast(species)) return labels;
        Set<String> more = new HashSet<>(labels);
        more.add(ULTRA_BEAST);
        return more;
    }

    private static List<Pooled> tagged(String tag, @Nullable ServerPlayer player) {
        List<Pooled> found = new ArrayList<>();
        for (PokemonEntry entry : PokemonTags.get(Wormholes.id(tag))) {
            Candidate candidate = entry.allows(player) ? candidate(entry) : null;
            if (candidate != null) found.add(new Pooled(candidate, entry));
        }
        return found;
    }

    private static @Nullable Candidate candidate(PokemonEntry entry) {
        Species species = entry.species();
        if (species == null || !species.getImplemented()) return null;
        FormData form = entry.form(species);
        String words = entry.words();
        return new Candidate("species=" + species.getResourceIdentifier() + (words.isEmpty() ? "" : " " + words),
                typeNames(form == null ? species.getTypes() : form.getTypes()));
    }

    private static @Nullable Species find(String id) {
        return PokemonEntry.find(id);
    }

    private static List<String> typeNames(Iterable<ElementalType> types) {
        List<String> names = new ArrayList<>();
        for (ElementalType type : types) names.add(type.getName().toLowerCase(Locale.ROOT));
        return names;
    }
}
