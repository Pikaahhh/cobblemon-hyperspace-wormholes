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

/**
 * The gameplay settings, config/hyperspace_wormholes_gameplay.json (written on first start), also shown under Config in the mods list.
 * Every default matches how the mod plays without the file. Pity of 0 turns that pity off. The ring lists run no rings,
 * one, two, top tier. wormholeRingWeights multiply the odds of each ring count. wormholeShinyOneIn is the shiny chance
 * of a regular wormhole Pokemon as "1 in N" for no rings up to three, the ring ones as they are after 5,000 light-years
 * (shorter rides get less, WormholePokemon.shinyChance); 0 is never. Files from before 2.1.0 had a base percent and a
 * multiplier per ring instead, which are turned into the four values once (migrate) and then left out of the file.
 * wormholeLegendaryShinyOneIn and wormholeUltraBeastShinyOneIn are the "1 in N" shiny odds of legendaries (mythicals
 * and paradox Pokemon too) and Ultra Beasts past wormholes and from the Item Analyser, hyperspaceLegendaryShinyOneIn
 * Hyperspace's legendary bosses; 0, the default, is Cobblemon's own shiny rate (specialShinyRate).
 * distortionStarWeights are relative weights for 1 to 5 stars in Progression, standardDistortionStarWeights in Standard.
 * The wormhole rarity settings (wormholeColourWeights, wormholeLegendaryChanceMultiplier, ultraBeastWorldWeights)
 * multiply the game's odds: 1 is normal and 0 is never. ultraBeastWorldWeights can also have the species names of Ultra
 * Beasts added by a datapack (ride.UltraBeasts). progressionBeatenUltraBeastWeight makes the worlds of Ultra
 * Beasts a Progression player has already beaten rarer until they beat Necrozma. showModeScreen asks players who
 * haven't picked a mode which one they want. A power multiplier of 1 is normal and 0 turns that power off. bossCatches
 * and cosmogSummon turn off catching a beaten boss and the Item Analyser's Cosmog. legendaryMonuments is MONUMENTS
 * (Legendary Monuments' own legendaries are left out of Hyperspace when it is installed) or BOTH. A server's values go
 * to its players (Sync), because the wormhole tunnel is worked out on both sides and has to match.
 * The distortion, hard mode, legendary and Data Monitor switches are gamerules (Wormholes). If an older file still has
 * them, moveToGameRules copies them into the world's gamerules once and drops them from the file.
 */
public final class GameplayConfig {
    public static final int RING_TIERS = 4, STARS = 5;
    public static final String MONUMENTS = "monuments", BOTH = "both";
    public static final List<String> COLOURS = List.of("red", "green", "yellow", "blue", "white", "purple", "orange", "gold");
    public static final List<String> ULTRA_BEASTS = List.of("nihilego", "buzzwole", "pheromosa", "xurkitree", "kartana",
            "celesteela", "guzzlord", "necrozma", "stakataka", "blacephalon", "poipole");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final String FILE = Wormholes.MOD_ID + "_gameplay.json";
    private static final double MOST = 1000, MOST_ONE_IN = 1_000_000;
    /** How far past the no-ring chance the old multiplier carried each ring count at 5,000 light-years, in percent. */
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

    /** "1 in N" for each ring count; the defaults round the game's chances at 5,000 light-years (1%, 10%, 19%, 36%) to 1 in 100, 10, 5 and 3. */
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

        /** The chance from 0 to 1: 0 is never, and 1 or less is always. */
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
            if (ServerPlayNetworking.canSend(handler.getPlayer(), Sync.TYPE)) ServerPlayNetworking.send(handler.getPlayer(), new Sync(GSON.toJson(instance)));
        });
        ServerLifecycleEvents.SERVER_STARTED.register(GameplayConfig::moveToGameRules);
    }

    private static void moveToGameRules(MinecraftServer server) {
        GameplayConfig c = instance;
        if (c.maxDistortionsPerPlayer == null && c.distortionMinutes == null && c.distortionBaseDistance == null
                && c.distortionsAvoidBases == null && c.bossHardModeAlwaysOn == null && c.monitorBreaksFromElectricMoves == null
                && c.monitorBreaksFromOtherMoves == null && c.hyperspaceLegendaries == null && c.wormholeLegendaries == null) return;
        GameRules rules = server.getGameRules();
        whole(server, rules, Wormholes.MAX_DISTORTIONS_PER_PLAYER, c.maxDistortionsPerPlayer, 2, 0, 16);
        whole(server, rules, Wormholes.DISTORTION_LIFE_TIME, c.distortionMinutes, 60, 1, 10080);
        whole(server, rules, Wormholes.DISTORTION_BASE_DISTANCE, c.distortionBaseDistance, 128, 0, 1000);
        toggle(server, rules, Wormholes.DISTORTION_AVOID_BASES, c.distortionsAvoidBases, false);
        toggle(server, rules, Wormholes.ENABLE_HARD_BOSS_MODE, c.bossHardModeAlwaysOn, false);
        toggle(server, rules, Wormholes.ENABLE_LEGENDARY_HYPERSPACE, c.hyperspaceLegendaries, true);
        toggle(server, rules, Wormholes.ENABLE_LEGENDARY_WORMHOLE, c.wormholeLegendaries, true);
        boolean electric = c.monitorBreaksFromElectricMoves == null || c.monitorBreaksFromElectricMoves;
        boolean other = c.monitorBreaksFromOtherMoves == null || c.monitorBreaksFromOtherMoves;
        if (electric != other) Wormholes.LOGGER.debug("Old Data Monitor settings were mixed (electric {}, other moves {}); moveBreaksMonitor stays on", electric, other);
        toggle(server, rules, Wormholes.MOVE_BREAKS_MONITOR, electric || other, true);
        c.maxDistortionsPerPlayer = c.distortionMinutes = c.distortionBaseDistance = null;
        c.distortionsAvoidBases = c.bossHardModeAlwaysOn = c.monitorBreaksFromElectricMoves = c.monitorBreaksFromOtherMoves = null;
        c.hyperspaceLegendaries = c.wormholeLegendaries = null;
        write();
    }

    private static void whole(MinecraftServer server, GameRules rules, GameRules.Key<GameRules.IntegerValue> key, Integer old, int fresh, int least, int most) {
        if (old == null || old == fresh || rules.getInt(key) != fresh) return;
        int value = Mth.clamp(old, least, most);
        rules.getRule(key).set(value, server);
        Wormholes.LOGGER.debug("Moved the old {} setting into this world's gamerule {} = {}", FILE, key.getId(), value);
    }

    private static void toggle(MinecraftServer server, GameRules rules, GameRules.Key<GameRules.BooleanValue> key, Boolean old, boolean fresh) {
        if (old == null || old == fresh || rules.getBoolean(key) != fresh) return;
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
        edited.keepOld(instance);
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

    private void keepOld(GameplayConfig from) {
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
        GameplayConfig fresh = new GameplayConfig();
        hoopaPity = Math.max(0, hoopaPity);
        necrozmaPity = Math.max(0, necrozmaPity);
        if (wormholeShinyOneIn == null) wormholeShinyOneIn = fresh.wormholeShinyOneIn;
        if (wormholeBaseShinyChance != null || wormholeShinyMultiplierPerRing != null) migrate();
        for (int i = 0; i < RING_TIERS; i++) wormholeShinyOneIn.set(i, oneIn(wormholeShinyOneIn.get(i), fresh.wormholeShinyOneIn.get(i)));
        wormholeRingWeights = list(wormholeRingWeights, fresh.wormholeRingWeights);
        if (Arrays.stream(wormholeRingWeights).sum() <= 0) wormholeRingWeights = fresh.wormholeRingWeights;
        wormholeColourWeights = weights(wormholeColourWeights, COLOURS, false);
        wormholeLegendaryChanceMultiplier = number(wormholeLegendaryChanceMultiplier);
        ultraBeastWorldWeights = weights(ultraBeastWorldWeights, ULTRA_BEASTS, true);
        progressionBeatenUltraBeastWeight = number(progressionBeatenUltraBeastWeight);
        wormholeLegendaryShinyOneIn = specialOneIn(wormholeLegendaryShinyOneIn);
        wormholeUltraBeastShinyOneIn = specialOneIn(wormholeUltraBeastShinyOneIn);
        hyperspaceLegendaryShinyOneIn = specialOneIn(hyperspaceLegendaryShinyOneIn);
        sparklingPowerMultiplier = number(sparklingPowerMultiplier);
        alphaPowerMultiplier = number(alphaPowerMultiplier);
        humungoPowerMultiplier = number(humungoPowerMultiplier);
        teensyPowerMultiplier = number(teensyPowerMultiplier);
        itemPowerMultiplier = number(itemPowerMultiplier);
        bigHaulPowerMultiplier = number(bigHaulPowerMultiplier);
        encounterPowerMultiplier = number(encounterPowerMultiplier);
        catchingPowerMultiplier = number(catchingPowerMultiplier);
        distortionStarWeights = stars(distortionStarWeights, fresh.distortionStarWeights);
        standardDistortionStarWeights = stars(standardDistortionStarWeights, fresh.standardDistortionStarWeights);
        if (!BOTH.equals(legendaryMonuments)) legendaryMonuments = MONUMENTS;
    }

    /** A file from before 2.1.0: its base percent and multiplier give each ring count's chance at 5,000 light-years. One left
     *  at the old defaults (1% and 1) takes the new rounded defaults instead. */
    private void migrate() {
        double base = wormholeBaseShinyChance == null ? 1 : Math.min(100, number(wormholeBaseShinyChance));
        double perRing = wormholeShinyMultiplierPerRing == null ? 1 : number(wormholeShinyMultiplierPerRing);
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

    private static double oneIn(double value, double fresh) {
        if (!Double.isFinite(value)) return fresh;
        return value <= 0 ? 0 : Math.max(1, Math.min(MOST_ONE_IN, value));
    }

    /** A legendary or Ultra Beast "1 in N": 0 (or anything below 0 or not a number) is Cobblemon's own rate. */
    private static double specialOneIn(double value) {
        return !Double.isFinite(value) || value <= 0 ? 0 : Math.max(1, Math.min(MOST_ONE_IN, value));
    }

    /** The "1 in N" a legendary or Ultra Beast setting rolls at: its own value, or Cobblemon's shiny rate when it's 0. */
    public static float specialShinyRate(double oneIn) {
        return oneIn > 0 ? (float) oneIn : Math.max(1f, Cobblemon.INSTANCE.getConfig().getShinyRate());
    }

    public boolean leaveToMonuments() {
        return !BOTH.equals(legendaryMonuments);
    }

    private static int[] stars(int[] read, int[] fresh) {
        if (read == null || read.length != STARS || Arrays.stream(read).anyMatch(w -> w < 0) || Arrays.stream(read).sum() <= 0) return fresh;
        return read;
    }

    private static Map<String, Double> ones(List<String> keys) {
        Map<String, Double> map = new LinkedHashMap<>();
        for (String key : keys) map.put(key, 1.0);
        return map;
    }

    /** The weight of each key, 1 when it's missing. With others, any other keys in read are kept too, as species names. */
    private static Map<String, Double> weights(Map<String, Double> read, List<String> keys, boolean others) {
        Map<String, Double> map = new LinkedHashMap<>();
        for (String key : keys) {
            Double value = read == null ? null : read.get(key);
            map.put(key, value == null ? 1 : number(value));
        }
        if (others && read != null) {
            read.forEach((key, value) -> {
                String name = key.substring(key.indexOf(':') + 1).toLowerCase(Locale.ROOT);
                if (value != null && !map.containsKey(name)) map.put(name, number(value));
            });
        }
        return map;
    }

    public static Map<String, Double> copyWeights(Map<String, Double> from) {
        return new LinkedHashMap<>(from);
    }

    /** How much a colour's wormholes are weighted (the colour names in COLOURS; the game's blue is WATER). */
    public double colourWeight(String colour) {
        Double value = wormholeColourWeights.get(colour.toLowerCase(Locale.ROOT));
        return value == null ? 1 : value;
    }

    /** How much a white wormhole is weighted towards this Ultra Beast's world (1 for any not listed). */
    public double ultraBeastWeight(String species) {
        String name = species.substring(species.indexOf(':') + 1).toLowerCase(Locale.ROOT);
        Double value = ultraBeastWorldWeights.get(name);
        return value == null ? 1 : value;
    }

    private static double[] list(double[] read, double[] fresh) {
        if (read == null || read.length != RING_TIERS) return fresh;
        double[] out = new double[RING_TIERS];
        for (int i = 0; i < RING_TIERS; i++) out[i] = number(read[i]);
        return out;
    }

    private static double number(double value) {
        return Double.isFinite(value) ? Math.max(0, Math.min(MOST, value)) : 1;
    }

    public double ringWeight(int rings) {
        return wormholeRingWeights[Math.min(rings, RING_TIERS - 1)];
    }
}
