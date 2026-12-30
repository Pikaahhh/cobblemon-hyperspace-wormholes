package dev.hyperspacewormholes.wormholes.ride;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.*;
import com.mojang.brigadier.suggestion.*;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import org.apache.commons.lang3.math.NumberUtils;
import org.jetbrains.annotations.Nullable;

public record WormholeOrder(String destination, @Nullable ResourceKey<Level> world, int rings, @Nullable String category,
                            @Nullable String pokemon, boolean ride) {
    public static final WormholeOrder WAYSTONES = new WormholeOrder("waystones", null, 0, null, null, true);
    public static final Codec<WormholeOrder> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("destination").forGetter(WormholeOrder::destination),
            Level.RESOURCE_KEY_CODEC.fieldOf("world").forGetter(WormholeOrder::world),
            Codec.INT.fieldOf("rings").forGetter(WormholeOrder::rings),
            Codec.STRING.optionalFieldOf("category").forGetter(order -> Optional.ofNullable(order.category)),
            Codec.STRING.optionalFieldOf("pokemon").forGetter(order -> Optional.ofNullable(order.pokemon)),
            Codec.BOOL.fieldOf("ride").forGetter(WormholeOrder::ride)
    ).apply(instance, (destination, world, rings, category, pokemon, ride) ->
            new WormholeOrder(destination, world, rings, category.orElse(null), pokemon.orElse(null), ride)));
    private static final List<String> OPTIONS = List.of("rings", "category", "pokemon", "ride");

    public @Nullable String choosePokemon(MinecraftServer server, RandomSource random, @Nullable ServerPlayer player) {
        if (pokemon != null || category != null) {
            return WormholePokemon.pickForOrder(server, world, category, pokemon, rings, random, player);
        }
        return UltraBeastWorlds.pickBeast(world, random);
    }

    public static WormholeOrder parse(StringReader reader) throws CommandSyntaxException {
        int start = reader.getCursor();
        String destination = reader.readUnquotedString().toLowerCase(Locale.ROOT);
        ResourceKey<Level> world = WormholeDestinations.findWorld(destination);
        if (world == null) throw fail(reader, start, "unknown_destination", destination);
        if (!reader.canRead() || reader.peek() != '[') return new WormholeOrder(destination, world, 0, null, null, false);

        int rings = 0;
        boolean ride = false;
        String category = null;
        String pokemon = null;
        reader.skip();
        reader.skipWhitespace();
        Set<String> seen = new HashSet<>();
        while (reader.canRead() && reader.peek() != ']') {
            int keyAt = reader.getCursor();
            String key = reader.readUnquotedString().toLowerCase(Locale.ROOT);
            if (!OPTIONS.contains(key)) throw fail(reader, keyAt, "unknown_option", key);
            if (!seen.add(key)) throw fail(reader, keyAt, "repeated_option", key);
            if (key.equals("category") && !WormholeDestinations.isWilds(world)) {
                throw fail(reader, keyAt, "category_only_wilds", destination);
            }
            reader.skipWhitespace();
            reader.expect('=');
            reader.skipWhitespace();
            switch (key) {
                case "rings" -> rings = readRings(reader);
                case "category" -> category = readCategory(reader);
                case "ride" -> ride = readRide(reader);
                default -> pokemon = readValue(reader);
            }
            if (category != null && pokemon != null) throw fail(reader, keyAt, "pokemon_and_category");
            skipComma(reader);
        }
        if (!reader.canRead()) throw fail(reader, reader.getCursor(), "unclosed_options");
        reader.skip();
        return new WormholeOrder(destination, world, rings, category, pokemon, ride);
    }

    private static int readRings(StringReader reader) throws CommandSyntaxException {
        int start = reader.getCursor();
        String value = readValue(reader);
        int rings = NumberUtils.toInt(value, -1);
        if (rings < 0 || rings > WarpTunnel.GAME_TOP_RINGS) {
            throw fail(reader, start, "bad_rings", value, WarpTunnel.GAME_TOP_RINGS);
        }
        return rings;
    }

    private static String readCategory(StringReader reader) throws CommandSyntaxException {
        int start = reader.getCursor();
        String category = readValue(reader);
        List<String> known = WormholePokemon.getCategories();
        if (!known.contains(category)) throw fail(reader, start, "unknown_category", category, String.join(", ", known));
        return category;
    }

    private static boolean readRide(StringReader reader) throws CommandSyntaxException {
        int start = reader.getCursor();
        String value = readValue(reader);
        if (!value.equals("true") && !value.equals("false")) throw fail(reader, start, "bad_ride", value);
        return value.equals("true");
    }

    private static void skipComma(StringReader reader) throws CommandSyntaxException {
        reader.skipWhitespace();
        if (reader.canRead() && reader.peek() == ',') {
            reader.skip();
            reader.skipWhitespace();
        } else if (!reader.canRead() || reader.peek() != ']') {
            throw fail(reader, reader.getCursor(), "unclosed_options");
        }
    }

    private static CommandSyntaxException fail(StringReader reader, int cursor, String message, Object... details) {
        reader.setCursor(cursor);
        return new SimpleCommandExceptionType(Component.translatable("hyperspace_wormholes.msg." + message, details))
                .createWithContext(reader);
    }

    private static String readValue(StringReader reader) throws CommandSyntaxException {
        if (reader.canRead() && StringReader.isQuotedStringStart(reader.peek())) {
            return reader.readQuotedString().toLowerCase(Locale.ROOT);
        }
        int start = reader.getCursor();
        while (reader.canRead() && ",] ".indexOf(reader.peek()) < 0) reader.skip();
        if (reader.getCursor() == start) throw fail(reader, start, "expected_value");
        return reader.getString().substring(start, reader.getCursor()).toLowerCase(Locale.ROOT);
    }

    private static CompletableFuture<Suggestions> suggest(SuggestionsBuilder builder) {
        String typed = builder.getRemaining().toLowerCase(Locale.ROOT);
        int bracket = typed.indexOf('[');
        if (bracket < 0) {
            suggest(builder, WormholeDestinations.getWorldNames(), typed, "[");
            return builder.buildFuture();
        }

        String inside = typed.substring(bracket + 1);
        if (inside.contains("]")) return builder.buildFuture();
        int entryStart = inside.lastIndexOf(',') + 1;
        String entry = inside.substring(entryStart).stripLeading();
        int entryCursor = builder.getStart() + typed.length() - entry.length();
        ResourceKey<Level> world = WormholeDestinations.findWorld(typed.substring(0, bracket));
        boolean wilds = world != null && WormholeDestinations.isWilds(world);
        int equals = entry.indexOf('=');
        if (equals < 0) {
            SuggestionsBuilder keys = builder.createOffset(entryCursor);
            suggestKeys(keys, entry, inside.substring(0, entryStart), wilds);
            return keys.buildFuture();
        }

        String value = entry.substring(equals + 1).stripLeading();
        SuggestionsBuilder values = builder.createOffset(entryCursor + entry.length() - value.length());
        List<String> options = switch (entry.substring(0, equals).trim()) {
            case "rings" -> List.of("0", "1", "2", "3");
            case "category" -> wilds ? WormholePokemon.getCategories() : List.of();
            case "pokemon" -> WormholePokemon.getSpeciesNames();
            case "ride" -> List.of("true", "false");
            default -> List.of();
        };
        suggest(values, options, value, ",", "]");
        return values.buildFuture();
    }

    private static void suggestKeys(SuggestionsBuilder builder, String typed, String before, boolean wilds) {
        Set<String> used = new HashSet<>();
        for (String option : before.split(",")) {
            if (option.indexOf('=') > 0) used.add(option.split("=")[0].trim());
        }
        for (String key : OPTIONS) {
            if (used.contains(key) || !key.startsWith(typed)) continue;
            if (key.equals("pokemon") && used.contains("category")) continue;
            if (key.equals("category") && (used.contains("pokemon") || !wilds)) continue;
            builder.suggest(key + "=");
        }
        if (typed.isEmpty()) builder.suggest("]");
    }

    private static void suggest(SuggestionsBuilder builder, List<String> options, String typed, String... endings) {
        for (String option : options) {
            if (!option.startsWith(typed)) continue;
            builder.suggest(option);
            if (!option.equals(typed)) continue;
            for (String ending : endings) builder.suggest(option + ending);
        }
    }

    public static final class Argument implements ArgumentType<WormholeOrder> {
        @Override
        public WormholeOrder parse(StringReader reader) throws CommandSyntaxException {
            return WormholeOrder.parse(reader);
        }

        @Override
        public <S> CompletableFuture<Suggestions> listSuggestions(CommandContext<S> context, SuggestionsBuilder builder) {
            return suggest(builder);
        }

        @Override
        public List<String> getExamples() {
            return List.of("cliff", "ultra_deep_sea", "cliff[rings=3,category=legendary]", "ultra_jungle[pokemon=buzzwole]",
                    "ultra_crater[ride=true]");
        }
    }
}
