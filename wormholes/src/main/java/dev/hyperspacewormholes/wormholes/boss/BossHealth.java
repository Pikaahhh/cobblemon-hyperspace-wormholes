package dev.hyperspacewormholes.wormholes.boss;

import com.cobblemon.mod.common.api.pokemon.stats.Stats;
import dev.hyperspacewormholes.wormholes.Wormholes;
import java.util.List;
import net.minecraft.util.Mth;

// More trainers means more max HP. While anyone's fighting Showdown has the real HP and this follows it, see ShowdownPool
final class BossHealth {
    private final Boss boss;
    int maxHp;
    int shownHp;
    private int baseHp;
    private int emptyTicks;
    private boolean hasPool;

    BossHealth(Boss boss, double fraction) {
        this.boss = boss;
        recalculate(fraction);
        shownHp = boss.hp;
    }

    double getFraction() {
        return boss.hp / (double) maxHp;
    }

    boolean isLowEnoughToCatch() {
        return boss.hp <= Math.max(1, (int) Math.floor(BossConfig.get().catchBelow * maxHp));
    }

    void recalculate(double fraction) {
        baseHp = Math.max(1, boss.entity.getPokemon().getStat(Stats.HP));
        maxHp = calculateMaxHp();
        applyFraction(fraction);
    }

    private int calculateMaxHp() {
        int fighting = (int) boss.trainers.stream().filter(trainer -> trainer.battle == null || trainer.isInBattle()).count();
        int count = Mth.clamp(fighting, 1, boss.def.getMaxTrainers());
        double multiplier = boss.hpPerTrainer * count;
        List<Double> scaling = boss.def.scaling;
        if (!scaling.isEmpty()) multiplier = scaling.get(Math.min(count, scaling.size()) - 1);
        return (int) Math.max(1, Math.round(baseHp * multiplier));
    }

    private void applyFraction(double fraction) {
        boss.hp = Mth.clamp((int) Math.round(fraction * maxHp), 1, maxHp);
    }

    void setFraction(double fraction) {
        applyFraction(fraction);
        sync();
    }

    void rescale() {
        int newMax = calculateMaxHp();
        if (newMax != maxHp) {
            boss.hp = Mth.clamp((int) Math.round(boss.hp * (double) newMax / maxHp), 1, newMax);
            maxHp = newMax;
            Wormholes.LOGGER.debug("[boss] {} rescaled for {} trainers: {}/{} HP", boss.getNameText(), boss.trainers.size(),
                    boss.hp, maxHp);
        }
        sync();
    }

    void sync() {
        if (!boss.trainers.isEmpty() || hasPool) {
            updatePool();
            if (!hasPool) setupPool();
            hasPool = true;
        }
        showCurrent();
        boss.hud.sendHealth();
        boss.save();
    }

    void showCurrent() {
        shownHp = boss.hp;
        boss.entity.getPokemon().setCurrentHealth(shownHp);
        for (BossTrainer trainer : boss.trainers) trainer.bossCopy.setCurrentHealth(shownHp);
    }

    void updatePool() {
        ShowdownPool.call("setHp", boss.id, boss.hp, maxHp);
    }

    private void setupPool() {
        ShowdownPool.call("setMoves", boss.id, String.join(",", boss.forms.getMoves()));
        ShowdownPool.call("banMoves", boss.id, String.join(",", boss.def.bannedMoves));
        if (boss.rules.hasUnevenSides()) ShowdownPool.call("unevenSides", boss.id);
        List<String> stages = boss.statStages.entrySet().stream().map(e -> e.getKey() + ":" + e.getValue()).toList();
        ShowdownPool.call("boost", boss.id, String.join(",", stages));
    }

    void readPool() {
        // Showdown can restart in the middle of a fight and then it doesn't know the boss anymore
        if (hasPool && ShowdownPool.wasReinstalled()) {
            updatePool();
            setupPool();
        }
        if (boss.trainers.isEmpty()) return;

        ShowdownPool.State state = ShowdownPool.readState(boss.id);
        if (state.max() != maxHp) {
            updatePool();
            return;
        }
        boss.statStages = state.getChangedStages();
        if (state.hp() == boss.hp) return;
        boss.hp = state.hp();
        boss.save();
    }

    void dropPool() {
        if (hasPool) ShowdownPool.call("dropPool", boss.id);
        hasPool = false;
    }

    void tickEmptyHeal() {
        if (!boss.trainers.isEmpty() || boss.isPaused()) {
            emptyTicks = 0;
            return;
        }
        emptyTicks++;
        if (emptyTicks != BossConfig.get().emptyHealSeconds * 20 || boss.hp >= maxHp) return;
        boss.hp = maxHp;
        sync();
    }
}
