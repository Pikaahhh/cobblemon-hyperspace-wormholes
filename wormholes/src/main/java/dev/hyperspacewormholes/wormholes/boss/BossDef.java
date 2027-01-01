package dev.hyperspacewormholes.wormholes.boss;

import com.google.gson.*;
import java.util.*;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

public final class BossDef {
    private static final int MAX_MOVES = 6;
    // Same order as STATS in showdown/boss.js
    public static final List<String> STATS = List.of("atk", "def", "spa", "spd", "spe", "accuracy", "evasion");
    private static final List<String> DEFAULT_BANNED_MOVES =
            List.of("fissure", "sheercold", "guillotine", "horndrill", "endeavor", "painsplit", "finalgambit", "superfang",
                    "naturesmadness", "ruination", "guardianofalola", "destinybond", "perishsong");

    public record Ultimate(String move, boolean zMove, double hpBelow, double hardAgainBelow) {}
    public record DefeatEffect(String id, int at, List<String> aspects) {}
    public record FormEffect(String id, int at, List<String> aspects, int count, int ticks) {}

    public record Form(double hpBelow, @Nullable String name, String properties, @Nullable String species, int level,
                       @Nullable String ability, @Nullable String item, @Nullable ResourceLocation heldItem, List<String> moves,
                       Map<String, Integer> boosts, @Nullable ResourceLocation music, @Nullable Ultimate ultimate,
                       @Nullable String zItem, float scale, @Nullable FormEffect effect, int powerUpTicks,
                       @Nullable BossCamera camera) {
        static final Form NONE = readForm(new JsonObject());
    }

    public record Variant(@Nullable String name, String properties, List<String> moves, @Nullable ResourceLocation music,
                          @Nullable BossCamera camera) {
        static final Variant NONE = readVariant(new JsonObject());
    }

    public final ResourceLocation id;
    public final @Nullable String name;
    public final String properties;
    public final String spawnSpecies;
    public final @Nullable String defeatedProperties;
    public final List<String> moves;
    public final List<String> bannedMoves;
    public final double hpPerTrainer;
    public final double openingSeconds;
    public final List<Double> scaling;
    public final int maxTrainers;
    public final int aiSkill;
    public final int powerUpTicks;
    public final int defeatTicks;
    public final int defeatFormTicks;
    public final float scale;
    public final Map<String, Integer> boosts;
    public final @Nullable ResourceLocation music;
    public final @Nullable Ultimate ultimate;
    public final @Nullable BossCamera camera;
    public final List<Form> forms;
    public final Map<String, Variant> variants = new LinkedHashMap<>();
    public final DefeatEffect defeatEffect;

    BossDef(ResourceLocation id, JsonObject json) {
        this.id = id;
        name = getString(json, "name", null);
        properties = getString(json, "properties", "");
        moves = readMoves(json);
        hpPerTrainer = getNumber(json, "hp_per_trainer", 0);
        if (json.get("scaling") instanceof JsonArray each) scaling = each.asList().stream().map(JsonElement::getAsDouble).toList();
        else scaling = List.of();
        maxTrainers = (int) getNumber(json, "max_trainers", 0);
        scale = (float) getNumber(json, "scale", 0);
        aiSkill = (int) getNumber(json, "ai_skill", -1);
        boosts = readBoosts(json);
        music = getId(json, "music");
        ultimate = readUltimate(json);
        camera = BossCamera.read(json);
        forms = getList(json, "forms").stream().map(form -> readForm(form.getAsJsonObject()))
                .sorted(Comparator.comparingDouble(Form::hpBelow).reversed()).toList();
        if (json.has("variants")) {
            json.getAsJsonObject("variants").asMap().forEach((key, value) -> variants.put(key, readVariant(value.getAsJsonObject())));
        }
        spawnSpecies = getString(json, "spawn_species", "");
        defeatedProperties = getString(json, "defeated_properties", null);
        powerUpTicks = (int) getNumber(json, "power_up_ticks", 80);
        defeatTicks = (int) getNumber(json, "defeat_ticks", 240);
        defeatFormTicks = (int) getNumber(json, "defeat_form_ticks", defeatTicks);
        JsonObject effect = getObject(json, "defeat_effect");
        defeatEffect = new DefeatEffect(getString(effect, "id", ""), (int) getNumber(effect, "at", 0), getStrings(effect, "aspects"));
        openingSeconds = getNumber(json, "opening_transition_seconds", 0);
        bannedMoves = json.get("banned_moves") instanceof JsonArray
                ? getStrings(json, "banned_moves").stream().map(BossDef::toId).toList() : DEFAULT_BANNED_MOVES;
    }

    public static BossDef createEmpty(ResourceLocation id) {
        return new BossDef(id, new JsonObject());
    }

    public Variant getVariant(String name) {
        return variants.getOrDefault(name, Variant.NONE);
    }

    public int getMaxTrainers() {
        if (maxTrainers > 0) return maxTrainers;
        return Math.max(1, BossConfig.get().maxTrainers);
    }

    public double getHpPerTrainer() {
        if (hpPerTrainer > 0) return hpPerTrainer;
        return BossConfig.get().hpPerTrainer;
    }

    public float getScale() {
        if (scale > 0) return scale;
        return BossConfig.get().scale;
    }

    public int getPowerUpTicks(Form form) {
        if (form.powerUpTicks() >= 0) return form.powerUpTicks();
        return powerUpTicks;
    }

    private static Form readForm(JsonObject json) {
        return new Form(getNumber(json, "hp_below", 0.5), getString(json, "name", null), getString(json, "properties", ""),
                getString(json, "species", null), (int) getNumber(json, "level", 0), getString(json, "ability", null),
                getString(json, "item", null), getId(json, "held_item"), readMoves(json), readBoosts(json), getId(json, "music"),
                readUltimate(json), getString(json, "z_item", null), Math.max(0, (float) getNumber(json, "scale", 0)),
                readEffect(json), (int) getNumber(json, "power_up_ticks", -1), BossCamera.read(json));
    }

    private static Variant readVariant(JsonObject json) {
        return new Variant(getString(json, "name", null), getString(json, "properties", ""), readMoves(json), getId(json, "music"),
                BossCamera.read(json));
    }

    private static @Nullable FormEffect readEffect(JsonObject json) {
        JsonObject effect = getObject(json, "effect");
        String id = getString(effect, "id", "");
        if (id.isBlank()) return null;
        int at = Math.max(0, (int) getNumber(effect, "at", 0));
        int count = Math.max(1, (int) getNumber(effect, "count", 30));
        int ticks = Math.max(1, (int) getNumber(effect, "ticks", 1));
        return new FormEffect(id, at, getStrings(effect, "aspects"), count, ticks);
    }

    private static @Nullable Ultimate readUltimate(JsonObject json) {
        JsonObject ultimate = getObject(json, "ultimate");
        String move = getString(ultimate, "move", null);
        if (move == null) return null;
        boolean isZMove = ultimate.has("zmove") && ultimate.get("zmove").getAsBoolean();
        return new Ultimate(toId(move), isZMove, getNumber(ultimate, "hp_below", 0.33), getNumber(ultimate, "hard_again_below", 0));
    }

    private static List<String> readMoves(JsonObject json) {
        return getStrings(json, "moves").stream().map(BossDef::toId).filter(id -> !id.isEmpty()).distinct().limit(MAX_MOVES).toList();
    }

    private static Map<String, Integer> readBoosts(JsonObject json) {
        Map<String, Integer> out = new LinkedHashMap<>();
        if (!json.has("boosts")) return out;
        json.getAsJsonObject("boosts").asMap().forEach((key, value) -> {
            String stat = key.toLowerCase(Locale.ROOT);
            if ((STATS.contains(stat) || stat.equals("highest")) && value.getAsInt() != 0) out.put(stat, value.getAsInt());
        });
        return out;
    }

    private static String getString(JsonObject json, String key, @Nullable String fallback) {
        if (json.get(key) instanceof JsonPrimitive value) return value.getAsString();
        return fallback;
    }

    private static double getNumber(JsonObject json, String key, double fallback) {
        if (json.has(key)) return json.get(key).getAsDouble();
        return fallback;
    }

    private static JsonObject getObject(JsonObject json, String key) {
        if (json.get(key) instanceof JsonObject object) return object;
        return new JsonObject();
    }

    private static List<JsonElement> getList(JsonObject json, String key) {
        if (json.has(key)) return json.getAsJsonArray(key).asList();
        return List.of();
    }

    private static List<String> getStrings(JsonObject json, String key) {
        return getList(json, key).stream().map(JsonElement::getAsString).toList();
    }

    private static @Nullable ResourceLocation getId(JsonObject json, String key) {
        String value = getString(json, key, "");
        if (value.isBlank()) return null;
        return ResourceLocation.parse(value);
    }

    private static String toId(String name) {
        return name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }
}
