package dev.hyperspacewormholes.hyperspace;

import com.cobblemon.mod.common.api.types.ElementalType;
import java.util.*;

public class TypeChart {
    private static final Map<String, Double> CHART = new HashMap<>();

    static {
        add("normal", "", "rock steel", "ghost");
        add("fire", "grass ice bug steel", "fire water rock dragon");
        add("water", "fire ground rock", "water grass dragon");
        add("electric", "water flying", "electric grass dragon", "ground");
        add("grass", "water ground rock", "fire grass poison flying bug dragon steel");
        add("ice", "grass ground flying dragon", "fire water ice steel");
        add("fighting", "normal ice rock dark steel", "poison flying psychic bug fairy", "ghost");
        add("poison", "grass fairy", "poison ground rock ghost", "steel");
        add("ground", "fire electric poison rock steel", "grass bug", "flying");
        add("flying", "grass fighting bug", "electric rock steel");
        add("psychic", "fighting poison", "psychic steel", "dark");
        add("bug", "grass psychic dark", "fire fighting poison flying ghost steel fairy");
        add("rock", "fire ice flying bug", "fighting ground steel");
        add("ghost", "psychic ghost", "dark", "normal");
        add("dragon", "dragon", "steel", "fairy");
        add("dark", "psychic ghost", "fighting dark fairy");
        add("steel", "ice rock fairy", "fire water electric steel");
        add("fairy", "fighting dragon dark", "fire poison steel");
    }

    // Strong against, weak against, then can't hit
    private static void add(String moveType, String... defenders) {
        double[] effects = {2, 0.5, 0};
        for (int i = 0; i < defenders.length; i++) {
            for (String type : defenders[i].split(" ")) CHART.put(moveType + " " + type, effects[i]);
        }
    }

    public static double getEffectiveness(ElementalType moveType, Iterable<ElementalType> defenderTypes) {
        double multiplier = 1;
        for (ElementalType type : defenderTypes) {
            multiplier *= CHART.getOrDefault((moveType.getName() + " " + type.getName()).toLowerCase(Locale.ROOT), 1.0);
        }
        return multiplier;
    }
}
