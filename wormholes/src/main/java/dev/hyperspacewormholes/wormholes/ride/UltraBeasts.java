package dev.hyperspacewormholes.wormholes.ride;

import com.google.gson.*;
import dev.hyperspacewormholes.wormholes.*;
import java.io.*;
import java.util.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.resource.*;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

public final class UltraBeasts implements SimpleSynchronousResourceReloadListener {
    static final FileToIdConverter FILES = FileToIdConverter.json(Wormholes.MOD_ID + "/ultra_beasts");
    private static final int RING_TIERS = 4;
    private static final List<String> ORDER = List.of("nihilego", "buzzwole", "pheromosa", "xurkitree", "kartana",
            "celesteela", "guzzlord", "necrozma", "stakataka", "blacephalon", "poipole");
    public static final Beast NECROZMA = new Beast(Wormholes.id("necrozma"), "cobblemon:necrozma",
            PokemonEntry.of("cobblemon:necrozma"), "necrozma", new double[]{1, 1, 1, 1}, Wormholes.ULTRA_MEGALOPOLIS, Counts.NONE,
            null, true, false);
    private static volatile Loaded loaded = Loaded.of(Map.of());
    private static volatile List<String> missing = List.of();

    public enum Counts { REQUIRED, POST_GAME, NONE }

    public record Beast(ResourceLocation id, String species, PokemonEntry entry, String name, double[] odds,
                        @Nullable ResourceKey<Level> home, Counts counts, @Nullable String progressAs, boolean fromWormholes,
                        boolean disabled) {}

    // Disabled ones aren't in the table or byName, and Necrozma is only in the table
    private record Loaded(List<Beast> table, Map<String, Beast> byName, Set<String> disabled) {
        static Loaded of(Map<ResourceLocation, Beast> files) {
            Map<String, Beast> byName = new LinkedHashMap<>();
            Set<String> disabled = new TreeSet<>();
            for (Beast beast : new TreeMap<>(files).values()) {
                Beast previous = byName.get(beast.name());
                if (beast.name().equals("necrozma")) {
                    Wormholes.LOGGER.warn(
                            "Skipping Ultra Beast file {}: Necrozma isn't an Ultra Beast here (ultraBeastWorldWeights can weight it)",
                            beast.id());
                } else if (beast.disabled()) {
                    disabled.add(beast.name());
                } else if (previous == null) {
                    byName.put(beast.name(), beast);
                } else {
                    Beast kept = previous.id().getNamespace().equals(Wormholes.MOD_ID) ? beast : previous;
                    Wormholes.LOGGER.warn("Ultra Beast files {} and {} are both {}: using {}",
                            previous.id(), beast.id(), beast.species(), kept.id());
                    byName.put(beast.name(), kept);
                }
            }
            byName.keySet().removeAll(disabled);
            List<Beast> table = new ArrayList<>(byName.values());
            table.add(NECROZMA);
            table.sort(Comparator.comparingInt(Loaded::getPlace).thenComparing(beast -> beast.id().toString()));
            return new Loaded(List.copyOf(table), Map.copyOf(byName), Set.copyOf(disabled));
        }

        private static int getPlace(Beast beast) {
            if (!ORDER.contains(beast.name())) return ORDER.size();
            return ORDER.indexOf(beast.name());
        }
    }

    public static void register() {
        ResourceManagerHelper.get(PackType.SERVER_DATA).registerReloadListener(new UltraBeasts());
        ServerLifecycleEvents.SERVER_STARTED.register(server -> warnAboutMistakes());
        ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, resources, success) -> warnAboutMistakes());
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            loaded = Loaded.of(Map.of());
            missing = List.of();
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> warnOperator(handler.getPlayer()));
    }

    public static List<Beast> table() {
        return loaded.table();
    }

    public static @Nullable Beast getBeast(String species) {
        return loaded.byName().get(getName(species));
    }

    public static boolean isDisabled(String species) {
        return loaded.disabled().contains(getName(species));
    }

    public static boolean isListed(String species) {
        return loaded.byName().containsKey(getName(species));
    }

    public static String getName(String species) {
        return species.substring(species.indexOf(':') + 1).trim().toLowerCase(Locale.ROOT);
    }

    public static @Nullable ResourceKey<Level> getHome(String species) {
        Beast beast = NECROZMA;
        if (!getName(species).equals("necrozma")) beast = getBeast(species);
        if (beast == null) return null;
        return beast.home();
    }

    public static List<Beast> getBeastsIn(ResourceKey<Level> world) {
        return table().stream().filter(beast -> beast.home() == world).toList();
    }

    @Override
    public ResourceLocation getFabricId() {
        return Wormholes.id("ultra_beasts");
    }

    @Override
    public void onResourceManagerReload(ResourceManager manager) {
        Map<ResourceLocation, Beast> files = new HashMap<>();
        FILES.listMatchingResources(manager).forEach((file, resource) -> {
            ResourceLocation id = FILES.fileToId(file);
            try (Reader reader = resource.openAsReader()) {
                files.put(id, parse(id, JsonParser.parseReader(reader).getAsJsonObject()));
            } catch (IOException | RuntimeException e) {
                Wormholes.LOGGER.error("Skipping Ultra Beast file {} from {}: {}", file, resource.sourcePackId(), e.getMessage());
            }
        });
        Loaded beasts = Loaded.of(files);
        loaded = beasts;
        String names = String.join(", ", beasts.byName().keySet());
        if (!beasts.disabled().isEmpty()) names += " (disabled: " + String.join(", ", beasts.disabled()) + ")";
        Wormholes.LOGGER.info("Loaded {} Ultra Beasts: {}", beasts.byName().size(), names);
    }

    private static Beast parse(ResourceLocation id, JsonObject json) {
        String pokemon = PokemonEntry.normalise(json.has("species") ? json.get("species").getAsString() : id.getPath());
        if (!pokemon.split(" ")[0].contains(":")) pokemon = "cobblemon:" + pokemon;
        String species = pokemon.split(" ")[0];
        if (ResourceLocation.tryParse(species) == null) throw new IllegalArgumentException("bad species " + species);

        boolean disabled = json.has("disabled") && json.get("disabled").getAsBoolean();
        boolean fromWormholes = !json.has("from_wormholes") || json.get("from_wormholes").getAsBoolean();
        double[] odds = new double[RING_TIERS];
        if (json.has("white_wormhole_odds")) odds = parseOdds(json.getAsJsonArray("white_wormhole_odds"));
        else if (fromWormholes && !disabled) throw new IllegalArgumentException("no white_wormhole_odds");

        ResourceKey<Level> home = json.has("home") ? parseHome(json.get("home")) : null;
        Counts counts = Counts.POST_GAME;
        if (json.has("progression")) counts = parseCounts(json.get("progression").getAsString());
        String progressAs = null;
        if (json.has("progress_as")) progressAs = getName(json.get("progress_as").getAsString());

        int[] levels = PokemonEntry.readLevels(json);
        PokemonEntry entry = new PokemonEntry(pokemon, 1, levels[0], levels[1], List.of());
        return new Beast(id, species, entry, getName(species), odds, home, counts, progressAs, fromWormholes, disabled);
    }

    private static ResourceKey<Level> parseHome(JsonElement home) {
        ResourceLocation world = ResourceLocation.tryParse(home.getAsString().trim().toLowerCase(Locale.ROOT));
        if (world == null) throw new IllegalArgumentException("bad home " + home);
        return ResourceKey.create(Registries.DIMENSION, world);
    }

    private static double[] parseOdds(JsonArray list) {
        if (list.size() != RING_TIERS) {
            throw new IllegalArgumentException("white_wormhole_odds needs " + RING_TIERS + " numbers (no rings to three)");
        }
        double[] odds = new double[RING_TIERS];
        for (int i = 0; i < RING_TIERS; i++) {
            odds[i] = list.get(i).getAsDouble();
            if (!Double.isFinite(odds[i]) || odds[i] < 0) {
                throw new IllegalArgumentException("white_wormhole_odds can't be below 0");
            }
        }
        return odds;
    }

    private static Counts parseCounts(String progression) {
        String value = progression.trim().toLowerCase(Locale.ROOT);
        return switch (value) {
            case "required" -> Counts.REQUIRED;
            case "post_game" -> Counts.POST_GAME;
            case "none" -> Counts.NONE;
            default -> throw new IllegalArgumentException("progression must be required, post_game or none, not " + value);
        };
    }

    private static void warnAboutMistakes() {
        WormholePools.validate();
        List<String> skipped = new ArrayList<>();
        boolean noCelesteela = false;
        for (Beast beast : loaded.byName().values()) {
            if (!WormholePokemon.isImplemented(beast.species())) {
                if (beast.name().equals("celesteela") && !UltraBeastProviders.isCccLoaded()) noCelesteela = true;
                else skipped.add(beast.name());
            }
            if (beast.progressAs() != null && !isListed(beast.progressAs())) {
                Wormholes.LOGGER.warn("Ultra Beast {} counts as {} in Progression, which has no Ultra Beast file",
                        beast.id(), beast.progressAs());
            }
        }
        missing = List.copyOf(skipped);
        if (!skipped.isEmpty()) Wormholes.LOGGER.warn(getMissingMessage());
        if (noCelesteela) {
            Wormholes.LOGGER.info("AllTheMons x Mega Showdown has no model for celesteela, so no wormhole leads there. The mod version of"
                    + " Complete Cobblemon Collection has one.");
        }
    }

    private static String getMissingMessage() {
        return "Hyperspace & Wormholes can't find these Ultra Beasts in Cobblemon (missing, or without a model), so no wormhole"
                + " leads to them: " + String.join(", ", missing) + ". They come from AllTheMons x Mega Showdown or the mod version of"
                + " Complete Cobblemon Collection: check that one of them is installed and up to date. To leave one out on purpose,"
                + " set \"disabled\": true in its hyperspace_wormholes/ultra_beasts file.";
    }

    private static void warnOperator(ServerPlayer player) {
        if (missing.isEmpty() || !player.createCommandSourceStack().hasPermission(Commands.LEVEL_GAMEMASTERS)) return;
        String message = "[Hyperspace & Wormholes] " + getMissingMessage();
        player.sendSystemMessage(Component.literal(message).withStyle(ChatFormatting.YELLOW));
    }
}
