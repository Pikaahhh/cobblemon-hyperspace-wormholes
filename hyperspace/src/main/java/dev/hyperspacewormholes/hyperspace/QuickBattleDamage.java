package dev.hyperspacewormholes.hyperspace;

import com.cobblemon.mod.common.api.moves.*;
import com.cobblemon.mod.common.api.pokemon.stats.Stats;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.cobblemon.mod.common.pokemon.Pokemon;
import com.google.common.collect.Iterables;
import java.util.*;
import net.minecraft.network.chat.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.*;
import org.jetbrains.annotations.Nullable;

public class QuickBattleDamage {
    private static final int MAX_LEVEL_GAP = 20;
    private static final int FAIR_LEVEL_GAP = 5;
    private static final double DAMAGE_BACK = 0.2;

    private static final Set<String> TWO_TO_FIVE_HITS = Set.of("armthrust", "barrage", "bonerush", "bulletseed", "cometpunch", "doubleslap",
            "furyattack", "furyswipes", "iciclespear", "pinmissile", "rockblast", "scaleshot", "spikecannon", "tailslap", "watershuriken");
    private static final Set<String> TWO_HITS = Set.of("bonemerang", "doublehit", "doublekick", "doubleironbash", "dragondarts", "dualchop",
            "dualwingbeat", "geargrind", "tachyoncutter", "twinbeam", "twineedle");
    // Triple Kick and Triple Axel count as 6 because each kick hits harder
    private static final Map<String, Integer> OTHER_HITS = Map.of("surgingstrikes", 3, "tripledive", 3, "triplekick", 6, "tripleaxel", 6,
            "populationbomb", 10);

    static void hitWild(@Nullable ServerPlayer player, PokemonEntity attacker, PokemonEntity wild, Move move) {
        Pokemon target = wild.getPokemon();
        Pokemon own = attacker.getPokemon();
        int levelGap = target.getLevel() - own.getLevel();
        MutableComponent message = Component.empty();
        if (Math.abs(levelGap) > MAX_LEVEL_GAP) {
            PokemonEntity loser = levelGap < 0 ? wild : attacker;
            loser.getPokemon().setCurrentHealth(0);
            message.append(loser.getDisplayName()).append(" fainted!");
        } else {
            int damage = rollDamage(own, target, move.getTemplate(), attacker.getRandom());
            target.setCurrentHealth(Math.max(0, target.getCurrentHealth() - damage));
            boolean superEffective = TypeChart.getEffectiveness(move.getType(), target.getTypes()) > 1;
            if (!target.isFainted() && !(Math.abs(levelGap) <= FAIR_LEVEL_GAP && superEffective)) {
                own.setCurrentHealth(Math.max(0, own.getCurrentHealth() - Mth.ceil(own.getMaxHealth() * DAMAGE_BACK)));
            }
            message.append(wild.getDisplayName()).append(target.isFainted() ? " fainted!" : " took " + damage + " damage!");
        }

        if (player == null) return;
        if (target.isFainted()) {
            Tasks.addProgress(player, Tasks.Kind.QUICK);
            Tasks.addProgress(player, Tasks.Kind.DEFEAT);
        }
        player.displayClientMessage(message, true);
    }

    private static int rollDamage(Pokemon attacker, Pokemon defender, MoveTemplate move, RandomSource random) {
        double roll = random.nextDouble();
        double attack = attacker.getStat(QuickBattles.isPhysical(move) ? Stats.ATTACK : Stats.SPECIAL_ATTACK);
        double defence = Math.max(1, defender.getStat(QuickBattles.isPhysical(move) ? Stats.DEFENCE : Stats.SPECIAL_DEFENCE));
        double base = (2.0 * attacker.getLevel() / 5 + 2) * move.getPower() * attack / defence / 50 + 2;
        double stab = Iterables.contains(attacker.getTypes(), move.getElementalType()) ? 1.5 : 1;
        return Math.max(1, (int) Math.floor(base * stab * (0.85 + roll * 0.15) * rollHits(move.getName(), random)));
    }

    private static int rollHits(String move, RandomSource random) {
        if (TWO_HITS.contains(move)) return 2;
        if (!TWO_TO_FIVE_HITS.contains(move)) return OTHER_HITS.getOrDefault(move, 1);
        float roll = random.nextFloat();
        if (roll < 0.35f) return 2;
        if (roll < 0.7f) return 3;
        if (roll < 0.85f) return 4;
        return 5;
    }
}
