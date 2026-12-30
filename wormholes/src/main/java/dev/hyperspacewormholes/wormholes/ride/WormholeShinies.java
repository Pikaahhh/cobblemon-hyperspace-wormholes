package dev.hyperspacewormholes.wormholes.ride;

import dev.hyperspacewormholes.wormholes.GameplayConfig;
import java.util.Set;
import net.minecraft.util.*;

final class WormholeShinies {
    private static final int SHINY_BOOST_PER_RING = 3;
    // Highest shiny chance in percent for zero to three rings, from the games
    private static final double[] GAME_SHINY_PERCENT = {1, 10, 19, 36};

    static boolean roll(Set<String> labels, RandomSource random) {
        return random.nextFloat() < 1 / getOneIn(labels);
    }

    static boolean rollForAnalyser(String name, RandomSource random) {
        Set<String> labels = WormholePokemon.getSpeciesLabels(name);
        double chance = WormholePokemon.isSpecial(labels) ? 1 / getOneIn(labels) : getChance(0, 1);
        return random.nextDouble() < chance;
    }

    static boolean rollWithRings(Set<String> labels, int rings, RandomSource random) {
        double base = GameplayConfig.get().wormholeShinyOneIn.getChance(0) * 100;
        double boost = base + SHINY_BOOST_PER_RING * Math.min(rings, WarpTunnel.GAME_TOP_RINGS);
        return random.nextFloat() < boost / getOneIn(labels);
    }

    static double getChance(int rings, int band) {
        GameplayConfig.ShinyOdds odds = GameplayConfig.get().wormholeShinyOneIn;
        int tier = Math.min(rings, GAME_SHINY_PERCENT.length - 1);
        double baseChance = odds.getChance(0);
        if (tier == 0) return baseChance;
        double percent = switch (tier) {
            case 1 -> band;
            case 2 -> 2 * band - 1;
            default -> 4 * band - 4;
        };
        double progress = (Math.max(1, percent) - 1) / (GAME_SHINY_PERCENT[tier] - 1);
        return Mth.clamp(baseChance + (odds.getChance(tier) - baseChance) * progress, 0, 1);
    }

    private static float getOneIn(Set<String> labels) {
        GameplayConfig config = GameplayConfig.get();
        if (labels.contains(WormholePokemon.ULTRA_BEAST)) return GameplayConfig.getSpecialShinyRate(config.wormholeUltraBeastShinyOneIn);
        return GameplayConfig.getSpecialShinyRate(WormholePokemon.isSpecial(labels) ? config.wormholeLegendaryShinyOneIn : 0);
    }
}
