package dev.hyperspacewormholes.wormholes.ride;

import dev.hyperspacewormholes.wormholes.GameplayConfig;
import com.cobblemon.mod.common.Cobblemon;
import com.cobblemon.mod.common.api.events.CobblemonEvents;
import com.cobblemon.mod.common.api.events.pokemon.ShinyChanceCalculationEvent;
import com.cobblemon.mod.common.api.pokedex.PokedexEntryProgress;
import com.cobblemon.mod.common.api.pokemon.PokemonSpecies;
import com.cobblemon.mod.common.api.types.ElementalType;
import com.cobblemon.mod.common.pokemon.FormData;
import com.cobblemon.mod.common.pokemon.Pokemon;
import com.cobblemon.mod.common.pokemon.PokemonSizeCategory;
import com.cobblemon.mod.common.pokemon.Species;
import dev.hyperspacewormholes.wormholes.WormholeConfig;
import dev.hyperspacewormholes.wormholes.Wormholes;
import dev.hyperspacewormholes.wormholes.PokemonTags;
import dev.hyperspacewormholes.wormholes.modes.HwModes;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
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

/**
 * Picks the wild Pokemon waiting past each tunnel wormhole from its colour, plus its level and its shiny and alpha odds from its rings.
 * Normal wormholes use the level tags, legendaries and Ultra Beasts have their own pools (Ultra Beasts' from their files, UltraBeasts), and the Ultra Space Wilds use each colour's pool file (WormholePools), some legendaries needing certain legendaries in the party as in the game.
 * Odds follow the wormhole's rings and the light-years flown (WarpTunnel.band); legendaries and Ultra Beasts use the shiny odds from the settings. Necrozma is only ever had by beating it (NecrozmaFight), and species Cobblemon hasn't implemented are skipped.
 * wormholeLegendaryChanceMultiplier and ultraBeastWorldWeights from the settings scale the legendary chance and each
 * Ultra Beast world's share.
 */
public final class WormholePokemon {
    public static final List<String> CATEGORIES = List.of("regular", "legendary", "mythical", "ultra_beast", "paradox");
    private static final String ULTRA_BEAST = "ultra_beast";
    private static final Set<String> SPECIAL = Set.of("legendary", "mythical", ULTRA_BEAST, "paradox");
    private static final int SHINY_BOOST_PER_RING = 3;
    /** The game's shiny percent for each ring count at the top light-year band (b = 10). */
    private static final double[] GAME_TOP_PERCENT = {1, 10, 19, 36};
    private static final float ALPHA_BASE = 0.02f;
    private static final float ALPHA_BOOST_PER_RING = 1.5f;
    private static final int[] LEVELS = {45, 65, 80};
    private static final int LEGENDARY_LEVEL = 75;
    private static final int GAME_LEVEL = 60;
    private static final float ANALYSER_SHINY_RATE = 16f;
    private static final int WILDS_LEGEND_RINGS = 3;
    private static final double OWNED_LEGEND_WEIGHT = 0.25;
    private static final double VISIT_LIGHT_YEARS = 5_000;
    private static final Set<String> CLONED_LEGENDS = Set.of("cosmog", "cosmoem", "solgaleo", "lunala");

    private record Candidate(String properties, List<String> types) {}

    private WormholePokemon() {}

    public static @Nullable String ultraBeastOfType(String type, RandomSource random) {
        String wanted = type.toLowerCase(Locale.ROOT);
        List<Candidate> pool = ultraBeasts().stream().filter(c -> c.types().contains(wanted)).toList();
        Candidate chosen = byUltraBeastWeight(pool, random);
        return chosen == null ? null : spawn(chosen, LEGENDARY_LEVEL, wildShiny(chosen, random));
    }

    /** The Item Analyser's regular Pokemon: every Wilds colour's pokemon list together, by their weights and levels,
     *  ones of the gem's type when there are any, else any of them. */
    public static @Nullable String regularOfType(String type, RandomSource random) {
        String wanted = type.toLowerCase(Locale.ROOT);
        List<Pooled> all = new ArrayList<>();
        for (WormholePools.Pool pool : WormholePools.wilds()) all.addAll(pooled(pool.pokemon()));
        List<Pooled> matching = all.stream().filter(p -> p.candidate().types().contains(wanted)).toList();
        List<Pooled> pool = matching.isEmpty() ? all : matching;
        if (pool.isEmpty()) return null;
        Pooled chosen = weighted(pool, null, random);
        return spawn(chosen.candidate(), chosen.entry().level(GAME_LEVEL, random), wildShiny(chosen.candidate(), random));
    }

    public static @Nullable String ultraBeastNamed(String species, RandomSource random) {
        Candidate chosen = candidate(species);
        return chosen == null ? null : spawn(chosen, LEGENDARY_LEVEL, wildShiny(chosen, random));
    }

    private static String spawn(Candidate c, int level, boolean shiny) {
        return c.properties() + " level=" + level + " shiny=" + shiny;
    }

    private static boolean wildShiny(Candidate c, RandomSource random) {
        return random.nextFloat() < 1 / shinyRate(find(speciesOf(c)));
    }

    /** "1 in N" for this species past a wormhole: the settings' Ultra Beast odds for an Ultra Beast, their legendary odds for
     *  a legendary, mythical or paradox Pokemon (0 in either is Cobblemon's own rate), and Cobblemon's rate for the rest. */
    private static float shinyRate(@Nullable Species species) {
        Set<String> labels = labels(species);
        GameplayConfig config = GameplayConfig.get();
        if (labels.contains(ULTRA_BEAST)) return GameplayConfig.specialShinyRate(config.wormholeUltraBeastShinyOneIn);
        if (labels.stream().anyMatch(SPECIAL::contains)) return GameplayConfig.specialShinyRate(config.wormholeLegendaryShinyOneIn);
        return GameplayConfig.specialShinyRate(0);
    }

    public static boolean analyserShiny(Pokemon pokemon, @Nullable ServerPlayer player, RandomSource random) {
        if (labels(pokemon.getSpecies()).stream().anyMatch(SPECIAL::contains)) return random.nextFloat() < 1 / shinyRate(pokemon.getSpecies());
        return random.nextDouble() < shinyChance(0, 1);
    }

    private static boolean shiny(float baseRate, Pokemon pokemon, @Nullable ServerPlayer player, RandomSource random) {
        float rate = baseRate;
        if (player != null) {
            ShinyChanceCalculationEvent event = new ShinyChanceCalculationEvent(baseRate, pokemon);
            CobblemonEvents.SHINY_CHANCE_CALCULATION.post(event);
            rate = event.calculate(player);
        }
        return random.nextFloat() < 1 / Math.max(1f, rate);
    }

    public static @Nullable String pick(WormholeType type, int rings, RandomSource random) {
        int difficulty = Math.max(1, type.difficulty());
        List<Candidate> pool = switch (type) {
            case WHITE -> ultraBeasts();
            case GOLD -> withoutClonedLegends(legendaries());
            default -> regular(difficulty);
        };
        Candidate chosen = type == WormholeType.WHITE ? byUltraBeastWeight(pool, random)
                : pool.isEmpty() ? null : pool.get(random.nextInt(pool.size()));
        if (chosen == null) return null;
        int level = type == WormholeType.WHITE || type == WormholeType.GOLD ? LEGENDARY_LEVEL : LEVELS[difficulty - 1];
        return spawn(chosen, level, ringShiny(chosen, rings, random));
    }

    public static @Nullable String wilds(MinecraftServer server, ResourceKey<Level> world, WormholeType type, int rings, double lightYears,
                                         RandomSource random, @Nullable ServerPlayer player) {
        WormholePools.Pool pool = WormholePools.of(world);
        boolean game = WormholeConfig.get().gameWormholeColours;
        int band = WarpTunnel.band(lightYears);
        double multiplier = GameplayConfig.get().wormholeLegendaryChanceMultiplier;
        boolean legend = server.getGameRules().getBoolean(Wormholes.ENABLE_LEGENDARY_WORMHOLE)
                && (game ? random.nextDouble() < legendChance(rings, band) * multiplier
                : rings >= WILDS_LEGEND_RINGS && (multiplier >= 1 || random.nextDouble() < multiplier));
        List<Pooled> legends = !legend ? List.of()
                : pooled(pool.legendaries()).stream().filter(p -> partyHas(player, p.entry().party())
                        && HwModes.legendaryAvailable(player, speciesOf(p.candidate()))).toList();
        List<Pooled> found = legends.isEmpty() ? pooled(pool.pokemon()) : legends;
        if (found.isEmpty()) return pick(type, rings, random);
        Pooled chosen = weighted(found, !legends.isEmpty() && game ? player : null, random);
        if (game) {
            return spawn(chosen.candidate(), chosen.entry().level(GAME_LEVEL, random),
                    legends.isEmpty() ? random.nextDouble() < shinyChance(rings, band) : wildShiny(chosen.candidate(), random));
        }
        int level = !legends.isEmpty() ? LEGENDARY_LEVEL : LEVELS[Math.max(1, type.difficulty()) - 1];
        return spawn(chosen.candidate(), chosen.entry().level(level, random), ringShiny(chosen.candidate(), rings, random));
    }

    /** A pool entry with its species found; species Cobblemon hasn't implemented, and ones that never come from a
     *  wormhole (Ultra Beasts, which keep their own worlds, Cosmog's line and Necrozma), are left out. */
    private record Pooled(Candidate candidate, WormholePools.Entry entry) {}

    private static List<Pooled> pooled(List<WormholePools.Entry> entries) {
        List<Pooled> found = new ArrayList<>();
        for (WormholePools.Entry entry : entries) {
            Candidate c = candidate(entry.pokemon());
            if (c == null || locked(c)) continue;
            found.add(new Pooled(c, entry));
        }
        return found;
    }

    /** Whether a wormhole Pokemon's properties are a legendary, mythical, paradox Pokemon or Ultra Beast. */
    public static boolean isLegendOrUltraBeast(String properties) {
        for (String part : properties.trim().split("\\s+")) {
            if (!part.startsWith("species=")) continue;
            Species species = find(part.substring("species=".length()));
            return species != null && labels(species).stream().anyMatch(SPECIAL::contains);
        }
        return false;
    }

    /** Whether a wormhole Pokemon's properties are an Ultra Beast. */
    public static boolean isUltraBeast(String properties) {
        for (String part : properties.trim().split("\\s+")) {
            if (!part.startsWith("species=")) continue;
            Species species = find(part.substring("species=".length()));
            return species != null && isUltraBeast(species);
        }
        return false;
    }

    private static boolean locked(Candidate c) {
        String species = speciesOf(c);
        if (CLONED_LEGENDS.contains(species) || species.equals("necrozma")) return true;
        Species s = find(species);
        return s != null && isUltraBeast(s);
    }

    /** By the entries' weights; with a player, a legendary they already own counts OWNED_LEGEND_WEIGHT as much (unless they own them all). */
    private static Pooled weighted(List<Pooled> pool, @Nullable ServerPlayer player, RandomSource random) {
        double[] weights = new double[pool.size()];
        double total = 0;
        boolean ownsAll = player != null && pool.stream().allMatch(p -> owns(player, p.candidate()));
        for (int i = 0; i < weights.length; i++) {
            weights[i] = pool.get(i).entry().weight() * (player != null && !ownsAll && owns(player, pool.get(i).candidate()) ? OWNED_LEGEND_WEIGHT : 1);
            total += weights[i];
        }
        double roll = random.nextDouble() * total;
        int i = 0;
        while (i < weights.length - 1 && roll >= weights[i]) roll -= weights[i++];
        return pool.get(i);
    }

    public static boolean known(String species) {
        return candidate(species) != null;
    }

    public static List<String> speciesNames() {
        return PokemonSpecies.getImplemented().stream().map(s -> s.getResourceIdentifier().getPath()).sorted().toList();
    }

    public static List<String> categories() {
        List<String> all = new ArrayList<>(CATEGORIES);
        all.addAll(WormholeDestinations.wildsNames());
        return all;
    }

    public static @Nullable String chosen(MinecraftServer server, ResourceKey<Level> world, @Nullable String category, @Nullable String species,
                                          int rings, RandomSource random, @Nullable ServerPlayer player) {
        ResourceKey<Level> poolOf = species == null ? WormholeDestinations.named(category) : null;
        if (poolOf != null && WormholeDestinations.isWilds(poolOf)) {
            return wilds(server, poolOf, WormholeDestinations.colourOf(poolOf), rings, VISIT_LIGHT_YEARS, random, player);
        }
        Candidate chosen = species != null ? candidate(species) : null;
        if (species == null && category != null) {
            List<Candidate> here = new ArrayList<>();
            if (WormholeDestinations.isWilds(world)) {
                WormholePools.Pool pool = WormholePools.of(world);
                for (Pooled p : pooled(pool.pokemon())) here.add(p.candidate());
                for (Pooled p : pooled(pool.legendaries())) here.add(p.candidate());
            }
            for (String beast : UltraBeastWorlds.beastsOf(world)) {
                Candidate own = candidate(beast);
                if (own != null) here.add(own);
            }
            List<Candidate> fits = here.stream().filter(c -> is(c, category)).toList();
            if (fits.isEmpty()) {
                fits = new ArrayList<>();
                for (Species s : PokemonSpecies.getImplemented()) {
                    Candidate c = candidate(s.getResourceIdentifier().toString());
                    if (c != null && is(c, category)) fits.add(c);
                }
            }
            if (!fits.isEmpty()) chosen = fits.get(random.nextInt(fits.size()));
        }
        if (chosen == null) return null;
        return spawn(chosen, GAME_LEVEL, is(chosen, "regular")
                ? random.nextDouble() < shinyChance(rings, WarpTunnel.band(VISIT_LIGHT_YEARS)) : wildShiny(chosen, random));
    }

    private static boolean is(Candidate c, String category) {
        Species s = find(speciesOf(c));
        Set<String> labels = labels(s);
        return category.equals("regular") ? labels.stream().noneMatch(SPECIAL::contains) : labels.contains(category);
    }

    public static @Nullable String ultraBeastWorld(int rings, RandomSource random) {
        return ultraBeastWorld(rings, random, species -> 1);
    }

    /** The Ultra Beasts (Necrozma left out) a white wormhole can lead to: implemented, and not weighted out by their odds or
     *  ultraBeastWorldWeights. */
    public static List<String> ultraBeastWorldSpecies() {
        List<String> out = new ArrayList<>();
        GameplayConfig config = GameplayConfig.get();
        for (UltraBeasts.Beast beast : UltraBeasts.table()) {
            if (beast == UltraBeasts.NECROZMA || !beast.fromWormholes() || candidate(beast.species()) == null
                    || config.ultraBeastWeight(beast.name()) <= 0) continue;
            if (Arrays.stream(beast.odds()).anyMatch(weight -> weight > 0)) out.add(beast.name());
        }
        return out;
    }

    /** ultraBeastWorld with each world's odds also multiplied by factor (given the species, e.g. "nihilego"). */
    public static @Nullable String ultraBeastWorld(int rings, RandomSource random, ToDoubleFunction<String> factor) {
        int tier = Math.min(WarpTunnel.GAME_TOP_RINGS, rings);
        List<Candidate> found = new ArrayList<>();
        List<Double> weights = new ArrayList<>();
        double total = 0;
        GameplayConfig config = GameplayConfig.get();
        for (UltraBeasts.Beast beast : UltraBeasts.table()) {
            if (!beast.fromWormholes()) continue;
            Candidate c = candidate(beast.species());
            double weight = beast.odds()[tier] * config.ultraBeastWeight(beast.name()) * factor.applyAsDouble(beast.name());
            if (c == null || weight <= 0) continue;
            found.add(c);
            weights.add(weight);
            total += weight;
        }
        if (total <= 0) return null;
        double roll = random.nextDouble() * total;
        int i = 0;
        while (i < weights.size() - 1 && roll >= weights.get(i)) roll -= weights.get(i++);
        return spawn(found.get(i), GAME_LEVEL, wildShiny(found.get(i), random));
    }

    private static @Nullable Candidate byUltraBeastWeight(List<Candidate> pool, RandomSource random) {
        GameplayConfig config = GameplayConfig.get();
        double total = 0;
        for (Candidate c : pool) total += config.ultraBeastWeight(speciesOf(c));
        if (total <= 0) return null;
        double roll = random.nextDouble() * total;
        for (Candidate c : pool) {
            double weight = config.ultraBeastWeight(speciesOf(c));
            if (weight <= 0) continue;
            if (roll < weight) return c;
            roll -= weight;
        }
        for (int i = pool.size() - 1; i >= 0; i--) if (config.ultraBeastWeight(speciesOf(pool.get(i))) > 0) return pool.get(i);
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

    /**
     * The game's chance for this many rings and light-year band, with the settings' four "1 in N" values standing for
     * the no-ring chance and each ring count's chance at the top band: a shorter ride gets the same share of the way
     * from the no-ring chance to its ring count's as the game's own numbers do (b% with one ring, 2b - 1% with two,
     * 4b - 4% with three, never under the no-ring chance), so the defaults roll as the game's.
     */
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

    private static boolean owns(@Nullable ServerPlayer player, Candidate c) {
        Species species = player == null ? null : find(speciesOf(c));
        return species != null && Cobblemon.INSTANCE.getPlayerDataManager().getPokedexData(player)
                .getHighestKnowledgeForSpecies(species.getResourceIdentifier()) == PokedexEntryProgress.OWNED;
    }

    private static boolean ringShiny(Candidate c, int rings, RandomSource random) {
        float shinyRate = shinyRate(find(speciesOf(c)));
        double base = GameplayConfig.get().wormholeShinyOneIn.chance(0) * 100;
        return random.nextFloat() < (base + SHINY_BOOST_PER_RING * Math.min(rings, WarpTunnel.GAME_TOP_RINGS)) / shinyRate;
    }

    private static boolean partyHas(@Nullable ServerPlayer player, List<String> species) {
        if (species.isEmpty()) return true;
        if (player == null) return false;
        Set<String> party = new HashSet<>();
        for (Pokemon pokemon : Cobblemon.INSTANCE.getStorage().getParty(player)) {
            party.add(pokemon.getSpecies().getResourceIdentifier().getPath());
        }
        return party.containsAll(species);
    }

    /** Whether this Pokemon may be an alpha: legendaries and mythicals can't be while enableLegendaryAlpha is off. */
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

    private static List<Candidate> withoutClonedLegends(List<Candidate> pool) {
        return pool.stream().filter(c -> !CLONED_LEGENDS.contains(speciesOf(c))).toList();
    }

    private static String speciesOf(Candidate c) {
        return c.properties().substring(c.properties().indexOf(':') + 1).split(" ")[0];
    }

    /** A white wormhole's pool without the game's colours: every implemented Ultra Beast, unless its file disables it or
     *  keeps it from wormholes. */
    private static List<Candidate> ultraBeasts() {
        List<Candidate> pool = new ArrayList<>();
        for (Species s : PokemonSpecies.getSpecies()) {
            String name = s.getResourceIdentifier().getPath();
            UltraBeasts.Beast beast = UltraBeasts.named(name);
            if (!s.getImplemented() || !isUltraBeast(s) || UltraBeasts.disabled(name) || beast != null && !beast.fromWormholes()) continue;
            pool.add(new Candidate("species=" + s.getResourceIdentifier(), typeNames(s.getTypes())));
        }
        return pool;
    }

    /** Whether this species has Cobblemon's ultra_beast label or an Ultra Beast file (UltraBeasts). */
    public static boolean isUltraBeast(Species species) {
        return species.getLabels().contains(ULTRA_BEAST) || UltraBeasts.listed(species.getResourceIdentifier().getPath());
    }

    /** The species' labels, with ultra_beast added if it only has an Ultra Beast file. */
    private static Set<String> labels(@Nullable Species species) {
        if (species == null) return Set.of();
        Set<String> labels = species.getLabels();
        if (labels.contains(ULTRA_BEAST) || !isUltraBeast(species)) return labels;
        Set<String> more = new HashSet<>(labels);
        more.add(ULTRA_BEAST);
        return more;
    }

    private static List<Candidate> legendaries() {
        return tagged(Wormholes.id("legendaries"));
    }

    private static List<Candidate> regular(int difficulty) {
        return tagged(Wormholes.id("wormhole_lv" + difficulty));
    }

    private static List<Candidate> tagged(ResourceLocation tag) {
        List<Candidate> found = new ArrayList<>();
        for (String entry : PokemonTags.get(tag)) {
            Candidate c = candidate(entry);
            if (c != null) found.add(c);
        }
        return found;
    }

    private static @Nullable Candidate candidate(String entry) {
        String[] parts = entry.trim().toLowerCase(Locale.ROOT).split("\\s+");
        if (parts.length == 0 || parts[0].isEmpty()) return null;
        Species species = find(parts[0]);
        if (species == null || !species.getImplemented()) return null;
        Iterable<ElementalType> types = species.getTypes();
        for (int i = 1; i < parts.length; i++) {
            for (FormData form : species.getForms()) {
                if (form.getAspects().contains(parts[i])) types = form.getTypes();
            }
        }
        StringBuilder properties = new StringBuilder("species=").append(species.getResourceIdentifier());
        for (int i = 1; i < parts.length; i++) properties.append(' ').append(parts[i]);
        return new Candidate(properties.toString(), typeNames(types));
    }

    private static @Nullable Species find(String id) {
        ResourceLocation location = id.contains(":") ? ResourceLocation.tryParse(id)
                : ResourceLocation.fromNamespaceAndPath("cobblemon", id);
        Species s = location == null ? null : PokemonSpecies.getByIdentifier(location);
        return s != null ? s : PokemonSpecies.getByName(id);
    }

    private static List<String> typeNames(Iterable<ElementalType> types) {
        List<String> names = new ArrayList<>();
        for (ElementalType t : types) names.add(t.getName().toLowerCase(Locale.ROOT));
        return names;
    }
}
