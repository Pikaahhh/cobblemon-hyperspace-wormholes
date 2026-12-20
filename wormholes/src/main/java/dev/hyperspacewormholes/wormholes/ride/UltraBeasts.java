package dev.hyperspacewormholes.wormholes.ride;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.hyperspacewormholes.wormholes.UltraBeastProviders;
import dev.hyperspacewormholes.wormholes.Wormholes;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * The Ultra Beasts white wormholes lead to, one file each in data/&lt;namespace&gt;/hyperspace_wormholes/ultra_beasts/,
 * read on server start and /reload. The mod's own are under its namespace (nihilego.json and so on); a datapack file at
 * the same id replaces one, and a file anywhere naming the same species is used instead of the mod's.
 * <pre>
 * {
 *   "species": "cobblemon:nihilego",        the Cobblemon species (default: the file's name)
 *   "white_wormhole_odds": [60, 2, 1, 1],   its weight with no rings, one, two and three, against the others'
 *   "home": "hyperspace_wormholes:ultra_deep_sea",  the dimension its wormhole leads to (default: none, the End)
 *   "progression": "required",              required, post_game or none (default post_game)
 *   "progress_as": "cobblemon:poipole",     counts as that Ultra Beast in Progression instead (Naganadel)
 *   "from_wormholes": false,                never waits past a wormhole (default true)
 *   "disabled": true                        takes it out: no wormhole leads to it and Progression doesn't ask for it
 * }
 * </pre>
 * white_wormhole_odds can be left out when from_wormholes is false. They're used with the game's wormhole colours
 * (WormholeConfig.gameWormholeColours); without those a white wormhole picks among all Ultra Beasts evenly. Either way
 * ultraBeastWorldWeights in the gameplay settings scales each one.
 * In Progression, required ones are beaten before Necrozma and post_game ones come after it. With none, white wormholes can
 * lead to it at any point and it's battled and caught as in Standard.
 * The species doesn't need Cobblemon's ultra_beast label, but it's skipped if Cobblemon hasn't implemented it. Necrozma has
 * no file; it's always NECROZMA.
 */
public final class UltraBeasts implements ResourceManagerReloadListener {
    private static final String DIRECTORY = Wormholes.MOD_ID + "/ultra_beasts";
    private static final int RINGS = 4;
    /** The order they're weighed in. Any others follow, by id. */
    private static final List<String> ORDER = List.of("nihilego", "buzzwole", "pheromosa", "xurkitree", "kartana",
            "celesteela", "guzzlord", "necrozma", "stakataka", "blacephalon", "poipole");
    /** AllTheMons x Mega Showdown only has a spawn file for these, not a model, so Cobblemon leaves them out. */
    private static final Set<String> ATM_LACKS = Set.of("celesteela");
    public static final Beast NECROZMA = new Beast(Wormholes.id("necrozma"), "cobblemon:necrozma", "necrozma",
            new double[]{1, 1, 1, 1}, Wormholes.ULTRA_MEGALOPOLIS, Counts.NONE, null, true, false);
    private static volatile Loaded loaded = Loaded.of(Map.of());
    /** The Ultra Beasts skipped at the last check, apart from the expected ones. */
    private static volatile List<String> missing = List.of();

    public enum Counts { REQUIRED, POST_GAME, NONE }

    /** One file's Ultra Beast. name is the species without its namespace, as progress and the settings keep it. */
    public record Beast(ResourceLocation id, String species, String name, double[] odds, @Nullable ResourceKey<Level> home,
                        Counts counts, @Nullable String progressAs, boolean fromWormholes, boolean disabled) {}

    /** The table with Necrozma in it, the Ultra Beasts by name, and the names of the disabled ones. */
    private record Loaded(List<Beast> table, Map<String, Beast> byName, Set<String> disabled) {
        static Loaded of(Map<ResourceLocation, Beast> files) {
            Map<String, Beast> byName = new LinkedHashMap<>();
            Set<String> disabled = new TreeSet<>();
            for (Beast beast : new TreeMap<>(files).values()) {
                if (beast.name().equals(NECROZMA.name())) {
                    Wormholes.LOGGER.warn("Skipping Ultra Beast file {}: Necrozma isn't an Ultra Beast here (ultraBeastWorldWeights can weight it)", beast.id());
                    continue;
                }
                if (beast.disabled()) {
                    disabled.add(beast.name());
                    continue;
                }
                Beast had = byName.get(beast.name());
                if (had != null) {
                    Beast kept = had.id().getNamespace().equals(Wormholes.MOD_ID) ? beast : had;
                    Wormholes.LOGGER.warn("Ultra Beast files {} and {} are both {}: using {}", had.id(), beast.id(), beast.species(), kept.id());
                    beast = kept;
                }
                byName.put(beast.name(), beast);
            }
            byName.keySet().removeAll(disabled);
            List<Beast> table = new ArrayList<>(byName.values());
            table.add(NECROZMA);
            table.sort(Comparator.comparingInt((Beast b) -> ORDER.contains(b.name()) ? ORDER.indexOf(b.name()) : ORDER.size())
                    .thenComparing(b -> b.id().toString()));
            return new Loaded(List.copyOf(table), Map.copyOf(byName), Set.copyOf(disabled));
        }
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent event) -> event.addListener(new UltraBeasts()));
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent event) -> check());
        NeoForge.EVENT_BUS.addListener((OnDatapackSyncEvent event) -> {
            if (event.getPlayer() == null) check();
        });
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> {
            loaded = Loaded.of(Map.of());
            missing = List.of();
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) tellOp(player);
        });
    }

    /** Every Ultra Beast that isn't disabled, and Necrozma, in weighing order. */
    public static List<Beast> table() {
        return loaded.table();
    }

    /** The Ultra Beast with this species name (namespace optional), or null if it has no file or is disabled. */
    public static @Nullable Beast named(String species) {
        return loaded.byName().get(nameOf(species));
    }

    public static boolean disabled(String species) {
        return loaded.disabled().contains(nameOf(species));
    }

    /** Whether this species has a file that isn't disabled. */
    public static boolean listed(String species) {
        return loaded.byName().containsKey(nameOf(species));
    }

    /** The world a white wormhole to this species (or Necrozma) leads to, or null if it has none. */
    public static @Nullable ResourceKey<Level> homeOf(String species) {
        String name = nameOf(species);
        Beast beast = name.equals(NECROZMA.name()) ? NECROZMA : loaded.byName().get(name);
        return beast == null ? null : beast.home();
    }

    /** The ones whose home is this world, in table order. */
    public static List<Beast> livingIn(ResourceKey<Level> world) {
        return loaded.table().stream().filter(beast -> beast.home() == world).toList();
    }

    public static String nameOf(String species) {
        return species.substring(species.indexOf(':') + 1).trim().toLowerCase(Locale.ROOT);
    }

    @Override
    public void onResourceManagerReload(ResourceManager manager) {
        Map<ResourceLocation, Beast> files = new LinkedHashMap<>();
        for (Map.Entry<ResourceLocation, Resource> entry : manager.listResources(DIRECTORY, file -> file.getPath().endsWith(".json")).entrySet()) {
            ResourceLocation file = entry.getKey();
            String path = file.getPath();
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath(file.getNamespace(),
                    path.substring(DIRECTORY.length() + 1, path.length() - ".json".length()));
            try (Reader reader = entry.getValue().openAsReader()) {
                files.put(id, parse(id, JsonParser.parseReader(reader).getAsJsonObject()));
            } catch (IOException | RuntimeException e) {
                Wormholes.LOGGER.error("Skipping Ultra Beast file {} from {}: {}", file, entry.getValue().sourcePackId(), e.getMessage());
            }
        }
        Loaded now = Loaded.of(files);
        loaded = now;
        Wormholes.LOGGER.info("Loaded {} Ultra Beasts: {}{}", now.byName().size(), String.join(", ", now.byName().keySet()),
                now.disabled().isEmpty() ? "" : " (disabled: " + String.join(", ", now.disabled()) + ")");
    }

    /** Reads one file. Throws IllegalArgumentException if something in it is wrong. */
    private static Beast parse(ResourceLocation id, JsonObject json) {
        String species = json.has("species") ? json.get("species").getAsString().trim().toLowerCase(Locale.ROOT) : id.getPath();
        if (!species.contains(":")) species = "cobblemon:" + species;
        if (ResourceLocation.tryParse(species) == null) throw new IllegalArgumentException("bad species " + species);
        boolean disabled = json.has("disabled") && json.get("disabled").getAsBoolean();
        boolean fromWormholes = !json.has("from_wormholes") || json.get("from_wormholes").getAsBoolean();
        double[] odds = new double[RINGS];
        if (json.has("white_wormhole_odds")) {
            odds = odds(json.getAsJsonArray("white_wormhole_odds"));
        } else if (fromWormholes && !disabled) {
            throw new IllegalArgumentException("no white_wormhole_odds");
        }
        ResourceKey<Level> home = null;
        if (json.has("home")) {
            ResourceLocation world = ResourceLocation.tryParse(json.get("home").getAsString().trim().toLowerCase(Locale.ROOT));
            if (world == null) throw new IllegalArgumentException("bad home " + json.get("home"));
            home = ResourceKey.create(Registries.DIMENSION, world);
        }
        Counts counts = json.has("progression") ? counts(json.get("progression").getAsString()) : Counts.POST_GAME;
        String progressAs = json.has("progress_as") ? nameOf(json.get("progress_as").getAsString()) : null;
        return new Beast(id, species, nameOf(species), odds, home, counts, progressAs, fromWormholes, disabled);
    }

    private static double[] odds(JsonArray list) {
        if (list.size() != RINGS) throw new IllegalArgumentException("white_wormhole_odds needs " + RINGS + " numbers (no rings to three)");
        double[] odds = new double[RINGS];
        for (int i = 0; i < RINGS; i++) {
            odds[i] = list.get(i).getAsDouble();
            if (!Double.isFinite(odds[i]) || odds[i] < 0) throw new IllegalArgumentException("white_wormhole_odds can't be below 0");
        }
        return odds;
    }

    private static Counts counts(String progression) {
        String value = progression.trim().toLowerCase(Locale.ROOT);
        return switch (value) {
            case "required" -> Counts.REQUIRED;
            case "post_game" -> Counts.POST_GAME;
            case "none" -> Counts.NONE;
            default -> throw new IllegalArgumentException("progression must be required, post_game or none, not " + value);
        };
    }

    /**
     * Logs which Ultra Beasts are skipped because Cobblemon doesn't have or hasn't implemented their species, and keeps them
     * for tellOp. The ones in ATM_LACKS are expected without Complete Cobblemon Collection, so they only get an info line.
     */
    private static void check() {
        List<String> skipped = new ArrayList<>(), expected = new ArrayList<>();
        boolean atmOnly = !UltraBeastProviders.cccLoaded();
        for (Beast beast : loaded.byName().values()) {
            if (!WormholePokemon.known(beast.species())) {
                if (atmOnly && ATM_LACKS.contains(beast.name())) expected.add(beast.name());
                else skipped.add(beast.name());
            }
            if (beast.progressAs() != null && named(beast.progressAs()) == null) {
                Wormholes.LOGGER.warn("Ultra Beast {} counts as {} in Progression, which has no Ultra Beast file", beast.id(), beast.progressAs());
            }
        }
        missing = List.copyOf(skipped);
        if (!skipped.isEmpty()) Wormholes.LOGGER.warn(missingMessage(skipped));
        if (!expected.isEmpty()) {
            Wormholes.LOGGER.info("AllTheMons x Mega Showdown has no model for {}, so no wormhole leads there. The mod version of Complete"
                    + " Cobblemon Collection has one.", String.join(", ", expected));
        }
    }

    private static String missingMessage(List<String> names) {
        return "Hyperspace & Wormholes can't find these Ultra Beasts in Cobblemon (missing, or without a model), so no wormhole leads to them: "
                + String.join(", ", names) + ". They come from AllTheMons x Mega Showdown or the mod version of Complete Cobblemon Collection:"
                + " check that one of them is installed and up to date. To leave one out on purpose, set \"disabled\": true in its"
                + " hyperspace_wormholes/ultra_beasts file.";
    }

    /** Tells an operator who joins which Ultra Beasts are missing. */
    private static void tellOp(ServerPlayer player) {
        List<String> names = missing;
        if (names.isEmpty() || !player.createCommandSourceStack().hasPermission(Commands.LEVEL_GAMEMASTERS)) return;
        player.sendSystemMessage(Component.literal("[Hyperspace & Wormholes] " + missingMessage(names)).withStyle(ChatFormatting.YELLOW));
    }
}
