package dev.hyperspacewormholes.wormholes;

import com.cobblemon.mod.common.Cobblemon;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.GameRules;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** The gameplay settings file, which servers also send to their players. */
public final class GameplayConfig {
    public static final int RING_TIERS = 4, STARS = 5;
    public static final String MONUMENTS = "monuments", BOTH = "both";
    public static final List<String> COLOURS = List.of("red", "green", "yellow", "blue", "white", "purple", "orange", "gold");
    public static final List<String> ULTRA_BEASTS = List.of("nihilego", "buzzwole", "pheromosa", "xurkitree", "kartana",
            "celesteela", "guzzlord", "necrozma", "stakataka", "blacephalon", "poipole");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final String FILE = Wormholes.MOD_ID + "_gameplay.json";
    private static final double MAX_NUMBER = 1000, MAX_ONE_IN = 1_000_000;
    private static final double[] LEGACY_RING_PERCENT = {0, 9, 18, 35};
    private static GameplayConfig instance = new GameplayConfig();
    private static volatile GameplayConfig synced;

    public int hoopaPity = 12;
    public int necrozmaPity = 12;
    public ShinyOdds wormholeShinyOneIn = new ShinyOdds();
    public Double wormholeBaseShinyChance;
    public Double wormholeShinyMultiplierPerRing;
    public double[] wormholeRingWeights = {1, 1, 1, 1};
    public Map<String, Double> wormholeColourWeights = ones(COLOURS);
    public double wormholeLegendaryChanceMultiplier = 1;
    public Map<String, Double> ultraBeastWorldWeights = ones(ULTRA_BEASTS);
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
    private Integer maxDistortionsPerPlayer, distortionMinutes, distortionBaseDistance;
    private Boolean distortionsAvoidBases, bossHardModeAlwaysOn, monitorBreaksFromElectricMoves, monitorBreaksFromOtherMoves,
            hyperspaceLegendaries, wormholeLegendaries;

    public static final class ShinyOdds {
        public double noRings = 100;
        public double oneRing = 10;
        public double twoRings = 5;
        public double threeRings = 3;

        public double get(int rings) {
            return switch (Math.min(rings, RING_TIERS - 1)) {
                case 0 -> noRings;
                case 1 -> oneRing;
                case 2 -> twoRings;
                default -> threeRings;
            };
        }

        public void set(int rings, double oneIn) {
            switch (Math.min(rings, RING_TIERS - 1)) {
                case 0 -> noRings = oneIn;
                case 1 -> oneRing = oneIn;
                case 2 -> twoRings = oneIn;
                default -> threeRings = oneIn;
            }
        }

        public double chance(int rings) {
            double oneIn = get(rings);
            return oneIn <= 0 ? 0 : Math.min(1, 1 / oneIn);
        }

        public ShinyOdds copy() {
            ShinyOdds to = new ShinyOdds();
            for (int i = 0; i < RING_TIERS; i++) to.set(i, get(i));
            return to;
        }
    }

    public record Sync(String json) implements CustomPacketPayload {
        public static final Type<Sync> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Wormholes.MOD_ID, "gameplay_config"));
        public static final StreamCodec<FriendlyByteBuf, Sync> CODEC =
                StreamCodec.of((buf, sync) -> buf.writeUtf(sync.json(), Short.MAX_VALUE), buf -> new Sync(buf.readUtf(Short.MAX_VALUE)));

        @Override
        public Type<Sync> type() {
            return TYPE;
        }
    }

    public static GameplayConfig get() {
        GameplayConfig from = synced;
        return from != null ? from : instance;
    }

    public static GameplayConfig local() {
        return instance;
    }

    public static void register() {
        load();
        PayloadTypeRegistry.playS2C().register(Sync.TYPE, Sync.CODEC);
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            if (ServerPlayNetworking.canSend(handler.getPlayer(), Sync.TYPE)) {
                ServerPlayNetworking.send(handler.getPlayer(), new Sync(GSON.toJson(instance)));
            }
        });
        ServerLifecycleEvents.SERVER_STARTED.register(GameplayConfig::moveToGameRules);
    }

    private static void moveToGameRules(MinecraftServer server) {
        GameplayConfig config = instance;
        if (!config.hasOldSettings()) return;
        GameRules rules = server.getGameRules();
        moveNumber(server, rules, Wormholes.MAX_DISTORTIONS_PER_PLAYER, config.maxDistortionsPerPlayer, 2, 0, 16);
        moveNumber(server, rules, Wormholes.DISTORTION_LIFE_TIME, config.distortionMinutes, 60, 1, 10080);
        moveNumber(server, rules, Wormholes.DISTORTION_BASE_DISTANCE, config.distortionBaseDistance, 128, 0, 1000);
        moveSwitch(server, rules, Wormholes.DISTORTION_AVOID_BASES, config.distortionsAvoidBases, false);
        moveSwitch(server, rules, Wormholes.ENABLE_HARD_BOSS_MODE, config.bossHardModeAlwaysOn, false);
        moveSwitch(server, rules, Wormholes.ENABLE_LEGENDARY_HYPERSPACE, config.hyperspaceLegendaries, true);
        moveSwitch(server, rules, Wormholes.ENABLE_LEGENDARY_WORMHOLE, config.wormholeLegendaries, true);
        boolean electric = config.monitorBreaksFromElectricMoves == null || config.monitorBreaksFromElectricMoves;
        boolean other = config.monitorBreaksFromOtherMoves == null || config.monitorBreaksFromOtherMoves;
        if (electric != other) {
            Wormholes.LOGGER.debug("Old Data Monitor settings were mixed (electric {}, other moves {}); moveBreaksMonitor stays on",
                    electric, other);
        }
        moveSwitch(server, rules, Wormholes.MOVE_BREAKS_MONITOR, electric || other, true);
        config.clearOldSettings();
        write();
    }

    private boolean hasOldSettings() {
        return maxDistortionsPerPlayer != null || distortionMinutes != null || distortionBaseDistance != null
                || distortionsAvoidBases != null || bossHardModeAlwaysOn != null || monitorBreaksFromElectricMoves != null
                || monitorBreaksFromOtherMoves != null || hyperspaceLegendaries != null || wormholeLegendaries != null;
    }

    private void clearOldSettings() {
        maxDistortionsPerPlayer = null;
        distortionMinutes = null;
        distortionBaseDistance = null;
        distortionsAvoidBases = null;
        bossHardModeAlwaysOn = null;
        monitorBreaksFromElectricMoves = null;
        monitorBreaksFromOtherMoves = null;
        hyperspaceLegendaries = null;
        wormholeLegendaries = null;
    }

    private static void moveNumber(MinecraftServer server, GameRules rules, GameRules.Key<GameRules.IntegerValue> key,
                                   Integer old, int defaultValue, int min, int max) {
        if (old == null || old == defaultValue || rules.getInt(key) != defaultValue) return;
        int value = Mth.clamp(old, min, max);
        rules.getRule(key).set(value, server);
        Wormholes.LOGGER.debug("Moved the old {} setting into this world's gamerule {} = {}", FILE, key.getId(), value);
    }

    private static void moveSwitch(MinecraftServer server, GameRules rules, GameRules.Key<GameRules.BooleanValue> key,
                                   Boolean old, boolean defaultValue) {
        if (old == null || old == defaultValue || rules.getBoolean(key) != defaultValue) return;
        rules.getRule(key).set(old, server);
        Wormholes.LOGGER.debug("Moved the old {} setting into this world's gamerule {} = {}", FILE, key.getId(), old);
    }

    public static void receive(Sync sync) {
        try {
            GameplayConfig read = GSON.fromJson(sync.json(), GameplayConfig.class);
            if (read != null) {
                read.tidy();
                synced = read;
            }
        } catch (RuntimeException e) {
            Wormholes.LOGGER.error("Couldn't read the server's gameplay settings", e);
        }
    }

    public static void forgetServer() {
        synced = null;
    }

    public static GameplayConfig defaults() {
        return new GameplayConfig();
    }

    public static void save(GameplayConfig edited, boolean ownWorld) {
        edited.tidy();
        edited.copyOldSettings(instance);
        instance = edited;
        if (ownWorld) synced = null;
        write();
    }

    private static Path path() {
        return FabricLoader.getInstance().getConfigDir().resolve(FILE);
    }

    private static void load() {
        Path path = path();
        try {
            if (Files.exists(path)) {
                GameplayConfig loaded = GSON.fromJson(Files.readString(path), GameplayConfig.class);
                if (loaded != null) instance = loaded;
            }
            instance.tidy();
        } catch (IOException | RuntimeException e) {
            Wormholes.LOGGER.error("Failed to read {}, using defaults", path, e);
            instance = new GameplayConfig();
        }
        write();
    }

    private static void write() {
        Path path = path();
        try {
            Files.writeString(path, GSON.toJson(instance));
        } catch (IOException e) {
            Wormholes.LOGGER.error("Failed to write {}", path, e);
        }
    }

    private void copyOldSettings(GameplayConfig from) {
        maxDistortionsPerPlayer = from.maxDistortionsPerPlayer;
        distortionMinutes = from.distortionMinutes;
        distortionBaseDistance = from.distortionBaseDistance;
        distortionsAvoidBases = from.distortionsAvoidBases;
        bossHardModeAlwaysOn = from.bossHardModeAlwaysOn;
        monitorBreaksFromElectricMoves = from.monitorBreaksFromElectricMoves;
        monitorBreaksFromOtherMoves = from.monitorBreaksFromOtherMoves;
        hyperspaceLegendaries = from.hyperspaceLegendaries;
        wormholeLegendaries = from.wormholeLegendaries;
    }

    private void tidy() {
        GameplayConfig defaults = new GameplayConfig();
        hoopaPity = Math.max(0, hoopaPity);
        necrozmaPity = Math.max(0, necrozmaPity);
        if (wormholeShinyOneIn == null) wormholeShinyOneIn = defaults.wormholeShinyOneIn;
        if (wormholeBaseShinyChance != null || wormholeShinyMultiplierPerRing != null) migrate();
        for (int i = 0; i < RING_TIERS; i++) {
            wormholeShinyOneIn.set(i, oneIn(wormholeShinyOneIn.get(i), defaults.wormholeShinyOneIn.get(i)));
        }
        wormholeRingWeights = ringWeights(wormholeRingWeights, defaults.wormholeRingWeights);
        if (Arrays.stream(wormholeRingWeights).sum() <= 0) wormholeRingWeights = defaults.wormholeRingWeights;
        wormholeColourWeights = weights(wormholeColourWeights, COLOURS, false);
        wormholeLegendaryChanceMultiplier = clampNumber(wormholeLegendaryChanceMultiplier);
        ultraBeastWorldWeights = weights(ultraBeastWorldWeights, ULTRA_BEASTS, true);
        progressionBeatenUltraBeastWeight = clampNumber(progressionBeatenUltraBeastWeight);
        wormholeLegendaryShinyOneIn = specialOneIn(wormholeLegendaryShinyOneIn);
        wormholeUltraBeastShinyOneIn = specialOneIn(wormholeUltraBeastShinyOneIn);
        hyperspaceLegendaryShinyOneIn = specialOneIn(hyperspaceLegendaryShinyOneIn);
        sparklingPowerMultiplier = clampNumber(sparklingPowerMultiplier);
        alphaPowerMultiplier = clampNumber(alphaPowerMultiplier);
        humungoPowerMultiplier = clampNumber(humungoPowerMultiplier);
        teensyPowerMultiplier = clampNumber(teensyPowerMultiplier);
        itemPowerMultiplier = clampNumber(itemPowerMultiplier);
        bigHaulPowerMultiplier = clampNumber(bigHaulPowerMultiplier);
        encounterPowerMultiplier = clampNumber(encounterPowerMultiplier);
        catchingPowerMultiplier = clampNumber(catchingPowerMultiplier);
        distortionStarWeights = starWeights(distortionStarWeights, defaults.distortionStarWeights);
        standardDistortionStarWeights = starWeights(standardDistortionStarWeights, defaults.standardDistortionStarWeights);
        if (!BOTH.equals(legendaryMonuments)) legendaryMonuments = MONUMENTS;
    }

    private void migrate() {
        double base = wormholeBaseShinyChance == null ? 1 : Math.min(100, clampNumber(wormholeBaseShinyChance));
        double perRing = wormholeShinyMultiplierPerRing == null ? 1 : clampNumber(wormholeShinyMultiplierPerRing);
        wormholeBaseShinyChance = null;
        wormholeShinyMultiplierPerRing = null;
        if (base == 1 && perRing == 1) return;
        for (int i = 0; i < RING_TIERS; i++) {
            double percent = Math.min(100, base + LEGACY_RING_PERCENT[i] * perRing);
            wormholeShinyOneIn.set(i, percent <= 0 ? 0 : 100 / percent);
        }
        Wormholes.LOGGER.debug("Shiny settings from before 2.1.0 ({}% base, x{} per ring) are now 1 in {}, {}, {} and {}", base, perRing,
                wormholeShinyOneIn.noRings, wormholeShinyOneIn.oneRing, wormholeShinyOneIn.twoRings, wormholeShinyOneIn.threeRings);
    }

    private static double oneIn(double value, double defaults) {
        if (!Double.isFinite(value)) return defaults;
        return value <= 0 ? 0 : Math.max(1, Math.min(MAX_ONE_IN, value));
    }

    private static double specialOneIn(double value) {
        return !Double.isFinite(value) || value <= 0 ? 0 : Math.max(1, Math.min(MAX_ONE_IN, value));
    }

    public static float specialShinyRate(double oneIn) {
        return oneIn > 0 ? (float) oneIn : Math.max(1f, Cobblemon.INSTANCE.getConfig().getShinyRate());
    }

    public boolean leaveToMonuments() {
        return !BOTH.equals(legendaryMonuments);
    }

    private static int[] starWeights(int[] read, int[] defaults) {
        if (read == null || read.length != STARS) return defaults;
        if (Arrays.stream(read).anyMatch(weight -> weight < 0) || Arrays.stream(read).sum() <= 0) return defaults;
        return read;
    }

    private static Map<String, Double> ones(List<String> keys) {
        Map<String, Double> map = new LinkedHashMap<>();
        for (String key : keys) map.put(key, 1.0);
        return map;
    }

    private static Map<String, Double> weights(Map<String, Double> read, List<String> keys, boolean keepOthers) {
        Map<String, Double> map = new LinkedHashMap<>();
        for (String key : keys) {
            Double value = read == null ? null : read.get(key);
            map.put(key, value == null ? 1 : clampNumber(value));
        }
        if (keepOthers && read != null) {
            read.forEach((key, value) -> {
                String name = key.substring(key.indexOf(':') + 1).toLowerCase(Locale.ROOT);
                if (value != null && !map.containsKey(name)) map.put(name, clampNumber(value));
            });
        }
        return map;
    }

    public static Map<String, Double> copyWeights(Map<String, Double> from) {
        return new LinkedHashMap<>(from);
    }

    public double colourWeight(String colour) {
        Double value = wormholeColourWeights.get(colour.toLowerCase(Locale.ROOT));
        return value == null ? 1 : value;
    }

    public double ultraBeastWeight(String species) {
        String name = species.substring(species.indexOf(':') + 1).toLowerCase(Locale.ROOT);
        Double value = ultraBeastWorldWeights.get(name);
        return value == null ? 1 : value;
    }

    private static double[] ringWeights(double[] read, double[] defaults) {
        if (read == null || read.length != RING_TIERS) return defaults;
        double[] out = new double[RING_TIERS];
        for (int i = 0; i < RING_TIERS; i++) out[i] = clampNumber(read[i]);
        return out;
    }

    private static double clampNumber(double value) {
        return Double.isFinite(value) ? Math.max(0, Math.min(MAX_NUMBER, value)) : 1;
    }

    public double ringWeight(int rings) {
        return wormholeRingWeights[Math.min(rings, RING_TIERS - 1)];
    }
}
