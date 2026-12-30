package dev.hyperspacewormholes.hyperspace;

import com.cobblemon.mod.common.CobblemonItemComponents;
import com.cobblemon.mod.common.api.types.*;
import com.cobblemon.mod.common.item.components.IngredientComponent;
import dev.hyperspacewormholes.wormholes.GameplayConfig;
import java.util.*;
import java.util.stream.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import org.jetbrains.annotations.Nullable;

public class DonutBoosts {
    public static final String RANDOM = "random";
    public static final String APPLE = "minecraft:enchanted_golden_apple";
    public static final float ALPHA_CHANCE = 0.05f;
    private static final float MINT_ALPHA_CHANCE = 0.05f;
    private static final float LEGENDARY_CHANCE = 0.05f;
    private static final float MEGA_CHANCE = 0.1f;
    private static final int MIN_SECONDS = 90;
    private static final int MAX_STARS = 5;

    private static final int[] STAR_SCORES = {120, 240, 350, 700, 960};
    private static final int[] SPARKLING_SCORES = {420, 525, 700};
    private static final int[] POWER_SCORES = {120, 200, 300};

    // One for each number of stars, starting at 0
    private static final Levels[] WILD_LEVELS = {new Levels(101, 120), new Levels(101, 120), new Levels(121, 135),
            new Levels(136, 150), new Levels(151, 165), new Levels(166, 185)};
    private static final Levels[] CAUGHT_LEVELS = {new Levels(13, 19), new Levels(13, 19), new Levels(15, 25),
            new Levels(20, 35), new Levels(35, 43), new Levels(50, 56)};
    private static final float[] CALORIE_DRAIN = {1f, 1f, 1.6f, 3.5f, 7.5f, 10f};

    private static final float[] MISSING_STARS_DRAIN = {1f, 1.5f, 2.5f};
    private static final int[] ALPHA_POWER_MULTIPLIERS = {1, 2, 4, 10};

    private static final Map<String, Integer> ITEM_RARITY = Map.of("minecraft:glistering_melon_slice", 1, "minecraft:golden_carrot", 1,
            "minecraft:golden_apple", 1, APPLE, 2);

    private record Levels(int min, int max) {
        int roll(RandomSource random) {
            return random.nextIntBetweenInclusive(min, max);
        }
    }

    public static List<String> getIngredients(ItemStack stack) {
        List<String> ids = new ArrayList<>();
        for (Tag berry : getData(stack).getList("berries", Tag.TAG_STRING)) ids.add(berry.getAsString());
        IngredientComponent ingredients = stack.get(CobblemonItemComponents.INGREDIENT);
        if (ingredients != null) ingredients.getIngredientIds().forEach(id -> ids.add(id.toString()));
        return ids;
    }

    // Only berries gets written by us, everything else in here comes from commands or datapacks
    static CompoundTag getData(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).getUnsafe().getCompound(Hyperspace.MOD_ID);
    }

    public static void addGridBerries(ItemStack stack, List<String> berries) {
        if (berries.isEmpty()) return;
        CompoundTag boosts = getData(stack).copy();
        ListTag list = new ListTag();
        for (String id : berries) list.add(StringTag.valueOf(id));
        boosts.put("berries", list);
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.put(Hyperspace.MOD_ID, boosts));
    }

    public static String getKind(List<String> ids) {
        int[] totals = DonutBerries.getFlavours(ids);
        int highest = IntStream.of(totals).max().getAsInt();
        if (highest == 0) return "plain";
        List<DonutFlavour> strongest = Stream.of(DonutFlavour.values())
                .filter(flavour -> flavour.getFrom(totals) == highest).toList();
        if (strongest.size() > 1) return "rainbow";
        return strongest.getFirst().donutKind;
    }

    static int getPower(int[] totals, DonutFlavour flavour, int[] scores) {
        int score = flavour.getFrom(totals);
        if (score < IntStream.of(totals).max().getAsInt()) return 0;
        return countReached(score, scores);
    }

    static int getPower(int[] totals, DonutFlavour flavour) {
        return getPower(totals, flavour, POWER_SCORES);
    }

    private static int countReached(int score, int[] scores) {
        int reached = 0;
        for (int needed : scores) {
            if (score >= needed) reached++;
        }
        return reached;
    }

    static int getSparklingPower(List<String> ids) {
        return getPower(DonutBerries.getFlavours(ids), DonutFlavour.SWEET, SPARKLING_SCORES);
    }

    static int getAlphaPower(List<String> ids) {
        if (getSparklingPower(ids) > 0) return 0;
        return getPower(DonutBerries.getFlavours(ids), DonutFlavour.SWEET);
    }

    private static int getStars(List<String> ids) {
        return countReached(IntStream.of(DonutBerries.getFlavours(ids)).sum(), STAR_SCORES);
    }

    public static int getStars(ItemStack stack) {
        return Math.min(MAX_STARS, Math.max(getData(stack).getInt("stars"), getStars(getIngredients(stack))));
    }

    private static int getCalories(List<String> ids, int stars) {
        int total = ids.stream().mapToInt(DonutBerries::getCalories).sum();
        return Math.round(total * (1 + 0.1f * stars));
    }

    public static int getCalories(ItemStack stack) {
        return getData(stack).getInt("calories") + getCalories(getIngredients(stack), getStars(stack));
    }

    public static int getSeconds(ItemStack stack, int distortionStars) {
        int missingStars = Math.clamp(distortionStars - getStars(stack), 0, MISSING_STARS_DRAIN.length - 1);
        float drain = CALORIE_DRAIN[Math.min(distortionStars, MAX_STARS)] * MISSING_STARS_DRAIN[missingStars];
        return Math.max(MIN_SECONDS, Math.round(getCalories(stack) / drain));
    }

    public static @Nullable String getLegendary(ItemStack stack) {
        CompoundTag data = getData(stack);
        if (data.contains("legendary", Tag.TAG_STRING)) return data.getString("legendary");
        if (data.getBoolean("legendary")) return RANDOM;
        return null;
    }

    public static @Nullable String getMega(ItemStack stack) {
        CompoundTag data = getData(stack);
        if (data.contains("mega")) return data.getString("mega");
        return null;
    }

    public static float getLegendaryShinyChance(ItemStack stack) {
        return getData(stack).getFloat("legendShiny");
    }

    public static float getLegendaryAlphaChance(ItemStack stack) {
        return getData(stack).getFloat("legendAlpha");
    }

    public static int getRarity(ItemStack stack) {
        return getIngredients(stack).stream().mapToInt(id -> ITEM_RARITY.getOrDefault(id, 0)).sum();
    }

    public static float getLegendaryChance(int stars) {
        if (stars >= MAX_STARS) return LEGENDARY_CHANCE;
        return 0;
    }

    public static float getMegaChance(int stars) {
        if (stars == 4) return MEGA_CHANCE;
        return 0;
    }

    public static int getShinyRolls(int rarity) {
        return 1 + 3 * rarity;
    }

    public static int getShinyRolls(ItemStack stack) {
        List<String> ids = getIngredients(stack);
        int sparkling = (int) Math.round(getSparklingPower(ids) * GameplayConfig.get().sparklingPowerMultiplier);
        CompoundTag data = getData(stack);
        int base = data.contains("shiny") ? data.getInt("shiny") : 1;
        return base + 3 * getRarity(stack) + 20 * Collections.frequency(ids, APPLE) + sparkling;
    }

    public static float getAlphaChance(ItemStack stack) {
        List<String> ids = getIngredients(stack);
        CompoundTag data = getData(stack);
        int alpha = data.contains("alpha") ? data.getInt("alpha") : 1;
        float power = 1 + (ALPHA_POWER_MULTIPLIERS[getAlphaPower(ids)] - 1) * (float) GameplayConfig.get().alphaPowerMultiplier;
        int mints = (int) ids.stream().filter(id -> id.matches("cobblemon:(red|blue|cyan|pink|green|white)_mint_leaf")).count();
        return Math.min(1f, ALPHA_CHANCE * alpha * power + MINT_ALPHA_CHANCE * mints);
    }

    public static int getMinLevel(int stars) {
        return WILD_LEVELS[stars].min;
    }

    public static int getMaxLevel(int stars) {
        return WILD_LEVELS[stars].max;
    }

    public static int rollWildLevel(int stars, RandomSource random) {
        return WILD_LEVELS[stars].roll(random);
    }

    public static int rollCaughtLevel(int stars, RandomSource random) {
        return CAUGHT_LEVELS[stars].roll(random);
    }

    public static String getStarText(int stars) {
        return "★".repeat(stars);
    }

    static MutableComponent getTypeName(String name) {
        ElementalType type = ElementalTypes.get(name);
        if (type == null) return Component.literal(name);
        return type.getDisplayName().copy().withColor(type.getHue());
    }
}
