package dev.hyperspacewormholes.wormholes;

import com.cobblemon.mod.common.Cobblemon;
import com.google.gson.*;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.*;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

public final class GameplayConfig {
    public static final int RING_TIERS = 4;
    public static final int STARS = 5;
    public static final String MONUMENTS = "monuments";
    public static final String BOTH = "both";
    public static final List<String> COLOURS = List.of("red", "green", "yellow", "blue", "white", "purple", "orange", "gold");
    public static final List<String> ULTRA_BEASTS = List.of("nihilego", "buzzwole", "pheromosa", "xurkitree", "kartana",
            "celesteela", "guzzlord", "necrozma", "stakataka", "blacephalon", "poipole");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final String FILE = Wormholes.MOD_ID + "_gameplay.json";
    private static final double MAX_NUMBER = 1000;
    private static final double MAX_ONE_IN = 1_000_000;
    // What each ring added to the shiny chance before 2.1.0
    private static final double[] LEGACY_RING_PERCENT = {0, 9, 18, 35};
    private static GameplayConfig instance = new GameplayConfig();
    private static OldGameplaySettings oldSettings = OldGameplaySettings.NONE;
    private static volatile GameplayConfig synced;

    // Rides without one before the next has to be it. 0 turns that off
    public int hoopaPity = 12;
    public int necrozmaPity = 12;
    public ShinyOdds wormholeShinyOneIn = new ShinyOdds();
    public Double wormholeBaseShinyChance;
    public Double wormholeShinyMultiplierPerRing;
    public double[] wormholeRingWeights = {1, 1, 1, 1};
    public Map<String, Double> wormholeColourWeights = createEqualWeights(COLOURS);
    public double wormholeLegendaryChanceMultiplier = 1;
    public Map<String, Double> ultraBeastWorldWeights = createEqualWeights(ULTRA_BEASTS);
    public double progressionBeatenUltraBeastWeight = 0.25;
    public double wormholeLegendaryShinyOneIn = 0;
    public double wormholeUltraBeastShinyOneIn = 0;
    public double hyperspaceLegendaryShinyOneIn = 0;
    public double sparklingPowerMultiplier = 1;
    public double alphaPowerMultiplier = 1;
    public double humungoPowerMultiplier = 1;
    public double teensyPowerMultiplier = 1;
    public double itemPowerMultiplier = 1;
    public double bigHaulPowerMultiplier = 1;
    public double encounterPowerMultiplier = 1;
    public double catchingPowerMultiplier = 1;
    public int[] distortionStarWeights = {35, 28, 20, 12, 5};
    public int[] standardDistortionStarWeights = {28, 26, 22, 16, 8};
    public boolean bossCatches = true;
    public boolean cosmogSummon = true;
    public String legendaryMonuments = MONUMENTS;
    public boolean showModeScreen = true;

    public static final class ShinyOdds {
        public double noRings = 100;
        public double oneRing = 10;
        public double twoRings = 5;
        public double threeRings = 3;

        public double get(int rings) {
            return switch (rings) {
                case 0 -> noRings;
                case 1 -> oneRing;
                case 2 -> twoRings;
                default -> threeRings;
            };
        }

        public void set(int rings, double oneIn) {
            switch (rings) {
                case 0 -> noRings = oneIn;
                case 1 -> oneRing = oneIn;
                case 2 -> twoRings = oneIn;
                default -> threeRings = oneIn;
            }
        }

        public double getChance(int rings) {
            return get(rings) <= 0 ? 0 : Math.min(1, 1 / get(rings));
        }
    }

    public record Sync(String json) implements CustomPacketPayload {
        public static final Type<Sync> TYPE = new Type<>(Wormholes.id("gameplay_config"));
        public static final StreamCodec<FriendlyByteBuf, Sync> CODEC =
                StreamCodec.of((buf, sync) -> buf.writeUtf(sync.json, Short.MAX_VALUE), buf -> new Sync(buf.readUtf(Short.MAX_VALUE)));

        @Override
        public Type<Sync> type() {
            return TYPE;
        }
    }

    public static GameplayConfig get() {
        return Objects.requireNonNullElse(synced, instance);
    }

    public static GameplayConfig local() {
        return instance;
    }

    public static GameplayConfig defaults() {
        return new GameplayConfig();
    }

    public static void forgetServer() {
        synced = null;
    }

    public static void register() {
        load();
        PayloadTypeRegistry.playS2C().register(Sync.TYPE, Sync.CODEC);
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> send(handler.player));
        ServerLifecycleEvents.SERVER_STARTED.register(GameplayConfig::moveOldSettings);
    }

    public static void send(ServerPlayer player) {
        if (ServerPlayNetworking.canSend(player, Sync.TYPE)) ServerPlayNetworking.send(player, new Sync(GSON.toJson(instance)));
    }

    private static void moveOldSettings(MinecraftServer server) {
        if (oldSettings.equals(OldGameplaySettings.NONE)) return;
        oldSettings.moveToGameRules(server);
        oldSettings = OldGameplaySettings.NONE;
        write();
    }

    public static void receive(Sync sync) {
        try {
            GameplayConfig config = GSON.fromJson(sync.json, GameplayConfig.class);
            config.validate();
            synced = config;
        } catch (RuntimeException e) {
            Wormholes.LOGGER.error("Couldn't read the server's gameplay settings", e);
        }
    }

    public static void save(GameplayConfig edited, boolean ownWorld) {
        edited.validate();
        instance = edited;
        if (ownWorld) synced = null;
        write();
    }

    private static Path getPath() {
        return FabricLoader.getInstance().getConfigDir().resolve(FILE);
    }

    private static void load() {
        try {
            String json = Files.exists(getPath()) ? Files.readString(getPath()) : "{}";
            GameplayConfig config = Objects.requireNonNullElse(GSON.fromJson(json, GameplayConfig.class), instance);
            oldSettings = Objects.requireNonNullElse(GSON.fromJson(json, OldGameplaySettings.class), OldGameplaySettings.NONE);
            config.validate();
            instance = config;
            write();
        } catch (IOException | RuntimeException e) {
            Wormholes.LOGGER.error("Failed to read {}, using defaults", getPath(), e);
        }
    }

    private static void write() {
        JsonObject json = GSON.toJsonTree(instance).getAsJsonObject();
        json.asMap().putAll(GSON.toJsonTree(oldSettings).getAsJsonObject().asMap());
        try {
            Files.writeString(getPath(), GSON.toJson(json));
        } catch (IOException e) {
            Wormholes.LOGGER.error("Failed to write {}", getPath(), e);
        }
    }

    private void validate() {
        GameplayConfig defaults = new GameplayConfig();
        hoopaPity = Math.max(0, hoopaPity);
        necrozmaPity = Math.max(0, necrozmaPity);
        validateShinyOdds(defaults);
        validateWeights(defaults);
        validatePowers();
        validateDistortions(defaults);
        if (isMonumentsOnly()) legendaryMonuments = MONUMENTS;
    }

    private void validateShinyOdds(GameplayConfig defaults) {
        if (wormholeShinyOneIn == null) wormholeShinyOneIn = defaults.wormholeShinyOneIn;
        if (wormholeBaseShinyChance != null || wormholeShinyMultiplierPerRing != null) migrateShinyChances();
        for (int i = 0; i < RING_TIERS; i++) {
            wormholeShinyOneIn.set(i, clampOneIn(wormholeShinyOneIn.get(i), defaults.wormholeShinyOneIn.get(i)));
        }
        wormholeLegendaryShinyOneIn = clampOneIn(wormholeLegendaryShinyOneIn, 0);
        wormholeUltraBeastShinyOneIn = clampOneIn(wormholeUltraBeastShinyOneIn, 0);
        hyperspaceLegendaryShinyOneIn = clampOneIn(hyperspaceLegendaryShinyOneIn, 0);
    }

    private void validateWeights(GameplayConfig defaults) {
        if (wormholeRingWeights == null || wormholeRingWeights.length != RING_TIERS) wormholeRingWeights = defaults.wormholeRingWeights;
        wormholeRingWeights = Arrays.stream(wormholeRingWeights).map(GameplayConfig::clampNumber).toArray();
        if (Arrays.stream(wormholeRingWeights).sum() <= 0) wormholeRingWeights = defaults.wormholeRingWeights;
        wormholeColourWeights = fillWeights(wormholeColourWeights, COLOURS, false);
        wormholeLegendaryChanceMultiplier = clampNumber(wormholeLegendaryChanceMultiplier);
        ultraBeastWorldWeights = fillWeights(ultraBeastWorldWeights, ULTRA_BEASTS, true);
        progressionBeatenUltraBeastWeight = clampNumber(progressionBeatenUltraBeastWeight);
    }

    private void validatePowers() {
        sparklingPowerMultiplier = clampNumber(sparklingPowerMultiplier);
        alphaPowerMultiplier = clampNumber(alphaPowerMultiplier);
        humungoPowerMultiplier = clampNumber(humungoPowerMultiplier);
        teensyPowerMultiplier = clampNumber(teensyPowerMultiplier);
        itemPowerMultiplier = clampNumber(itemPowerMultiplier);
        bigHaulPowerMultiplier = clampNumber(bigHaulPowerMultiplier);
        encounterPowerMultiplier = clampNumber(encounterPowerMultiplier);
        catchingPowerMultiplier = clampNumber(catchingPowerMultiplier);
    }

    private void validateDistortions(GameplayConfig defaults) {
        distortionStarWeights = validateStarWeights(distortionStarWeights, defaults.distortionStarWeights);
        standardDistortionStarWeights = validateStarWeights(standardDistortionStarWeights, defaults.standardDistortionStarWeights);
    }

    private void migrateShinyChances() {
        double base = wormholeBaseShinyChance == null ? 1 : Math.min(100, clampNumber(wormholeBaseShinyChance));
        double perRing = wormholeShinyMultiplierPerRing == null ? 1 : clampNumber(wormholeShinyMultiplierPerRing);
        wormholeBaseShinyChance = null;
        wormholeShinyMultiplierPerRing = null;
        if (base == 1 && perRing == 1) return;
        for (int i = 0; i < RING_TIERS; i++) {
            double percent = Math.min(100, base + LEGACY_RING_PERCENT[i] * perRing);
            wormholeShinyOneIn.set(i, percent <= 0 ? 0 : 100 / percent);
        }
    }

    private static double clampNumber(double value) {
        return Double.isFinite(value) ? Math.clamp(value, 0, MAX_NUMBER) : 1;
    }

    private static double clampOneIn(double value, double fallback) {
        if (!Double.isFinite(value)) return fallback;
        if (value <= 0) return 0;
        return Math.clamp(value, 1, MAX_ONE_IN);
    }

    private static int[] validateStarWeights(int[] weights, int[] defaults) {
        boolean isUsable = weights != null && weights.length == STARS && Arrays.stream(weights).allMatch(weight -> weight >= 0);
        return isUsable && Arrays.stream(weights).sum() > 0 ? weights : defaults;
    }

    private static Map<String, Double> createEqualWeights(List<String> keys) {
        Map<String, Double> map = new LinkedHashMap<>();
        for (String key : keys) map.put(key, 1.0);
        return map;
    }

    private static Map<String, Double> fillWeights(Map<String, Double> weights, List<String> keys, boolean keepOthers) {
        Map<String, Double> result = createEqualWeights(keys);
        if (weights == null) return result;
        weights.values().removeIf(Objects::isNull);
        result.replaceAll((key, defaultWeight) -> clampNumber(weights.getOrDefault(key, defaultWeight)));
        if (keepOthers) weights.forEach((key, value) -> result.putIfAbsent(getSpeciesName(key), clampNumber(value)));
        return result;
    }

    private static String getSpeciesName(String species) {
        return species.substring(species.indexOf(':') + 1).toLowerCase(Locale.ROOT);
    }

    public double getColourWeight(String colour) {
        return wormholeColourWeights.getOrDefault(colour.toLowerCase(Locale.ROOT), 1.0);
    }

    public double getUltraBeastWeight(String species) {
        return ultraBeastWorldWeights.getOrDefault(getSpeciesName(species), 1.0);
    }

    public double getRingWeight(int rings) {
        return wormholeRingWeights[Math.min(rings, RING_TIERS - 1)];
    }

    public boolean isMonumentsOnly() {
        return !BOTH.equals(legendaryMonuments);
    }

    public static float getSpecialShinyRate(double oneIn) {
        if (oneIn > 0) return (float) oneIn;
        return Math.max(1f, Cobblemon.INSTANCE.getConfig().getShinyRate());
    }
}
