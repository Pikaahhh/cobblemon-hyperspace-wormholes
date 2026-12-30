package dev.hyperspacewormholes.hyperspace;

import com.cobblemon.mod.common.api.berry.*;
import java.util.*;
import net.minecraft.resources.ResourceLocation;

public class DonutBerries {
    private static final int HYPERSPACE_BERRY_STRENGTH = 4;
    private static final int TYPE_BERRY_CALORIES = 70;

    public static final Map<String, String> TYPE_BERRIES = new LinkedHashMap<>();
    private static final Map<String, Integer> CALORIES = new HashMap<>();
    private static final Map<String, String> NORMAL_BERRIES = new HashMap<>();

    static {
        for (String berry : List.of("cheri", "chesto", "pecha", "rawst", "aspear", "oran", "persim")) addBerry(berry, 60);
        for (String berry : List.of("lum", "sitrus", "pomeg", "kelpsy", "qualot", "hondew", "grepa", "tamato")) {
            addBerry(berry, 65);
        }
        addTypeBerry("normal", "chilan", 370);
        addTypeBerry("fire", "occa", 180);
        addTypeBerry("water", "passho", 200);
        addTypeBerry("grass", "rindo", 210);
        addTypeBerry("electric", "wacan", 160);
        addTypeBerry("ice", "yache", 250);
        addTypeBerry("fighting", "chople", 250);
        addTypeBerry("poison", "kebia", 270);
        addTypeBerry("ground", "shuca", 230);
        addTypeBerry("flying", "coba", 240);
        addTypeBerry("psychic", "payapa", 300);
        addTypeBerry("bug", "tanga", 300);
        addTypeBerry("rock", "charti", 330);
        addTypeBerry("ghost", "kasib", 270);
        addTypeBerry("dragon", "haban", 370);
        addTypeBerry("dark", "colbur", 370);
        addTypeBerry("steel", "babiri", 400);
        addTypeBerry("fairy", "roseli", 340);
    }

    public static final List<String> TYPES = List.copyOf(TYPE_BERRIES.keySet());

    private static void addBerry(String name, int calories) {
        CALORIES.put("cobblemon:" + name + "_berry", calories);
    }

    private static void addTypeBerry(String type, String name, int calories) {
        String hyperspaceId = "hyperspace_wormholes:hyperspace_" + name + "_berry";
        addBerry(name, TYPE_BERRY_CALORIES);
        CALORIES.put(hyperspaceId, calories);
        NORMAL_BERRIES.put(hyperspaceId, "cobblemon:" + name + "_berry");
        TYPE_BERRIES.put(type, name + "_berry");
    }

    public static boolean isBerry(String id) {
        return CALORIES.containsKey(id);
    }

    static int getCalories(String id) {
        return CALORIES.getOrDefault(id, 0);
    }

    public static int[] getFlavours(List<String> ids) {
        int[] totals = new int[DonutFlavour.values().length];
        for (String id : ids) {
            if (!isBerry(id)) continue;
            Berry berry = Berries.getByIdentifier(ResourceLocation.parse(NORMAL_BERRIES.getOrDefault(id, id)));
            if (berry == null) continue;
            int strength = NORMAL_BERRIES.containsKey(id) ? HYPERSPACE_BERRY_STRENGTH : 1;
            for (DonutFlavour flavour : DonutFlavour.values()) {
                totals[flavour.ordinal()] += berry.flavor(flavour.flavour) * strength;
            }
        }
        return totals;
    }
}
