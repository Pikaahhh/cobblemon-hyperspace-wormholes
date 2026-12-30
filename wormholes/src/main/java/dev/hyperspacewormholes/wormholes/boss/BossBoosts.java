package dev.hyperspacewormholes.wormholes.boss;

import com.cobblemon.mod.common.api.pokemon.stats.*;
import com.cobblemon.mod.common.pokemon.FormData;
import java.util.*;
import java.util.function.Predicate;

final class BossBoosts {
    private static final List<Stats> BATTLE_STATS = List.of(Stats.ATTACK, Stats.DEFENCE, Stats.SPECIAL_ATTACK, Stats.SPECIAL_DEFENCE,
            Stats.SPEED);

    static List<String> findStats(String boost, FormData form, boolean hard) {
        return switch (boost) {
            case "highest" -> hard ? getIds(stat -> true) : findByRank(form, BATTLE_STATS.size() - 1);
            case "second_lowest" -> findByRank(form, 1);
            default -> List.of(boost);
        };
    }

    // Rank 0 is the lowest base stat. A few of them can be the same and then they all go up
    private static List<String> findByRank(FormData form, int rank) {
        Map<Stat, Integer> baseStats = form.getBaseStats();
        int[] sorted = BATTLE_STATS.stream().mapToInt(stat -> baseStats.getOrDefault(stat, 0)).sorted().toArray();
        return getIds(stat -> baseStats.getOrDefault(stat, 0) == sorted[rank]);
    }

    private static List<String> getIds(Predicate<Stats> filter) {
        return BATTLE_STATS.stream().filter(filter).map(Stats::getShowdownId).toList();
    }
}
