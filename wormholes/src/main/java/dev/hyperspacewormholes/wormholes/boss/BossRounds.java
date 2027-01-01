package dev.hyperspacewormholes.wormholes.boss;

import dev.hyperspacewormholes.wormholes.Wormholes;
import java.util.*;
import org.jetbrains.annotations.Nullable;

// A round starts once everyone's picked a move. Showdown holds all the battles and plays one move at a time, whichever is next
// out of all of them, and nothing goes on until every trainer has seen it
final class BossRounds {
    private static final int SETTLE_TICKS = 8;
    private static final Set<String> SINGLE_TARGET_TYPES = Set.of("normal", "any", "adjacentFoe", "randomNormal");

    private final Boss boss;
    private boolean usedStartBoosts;
    private int idleTicks;
    private @Nullable UUID aimedPlayer;

    BossRounds(Boss boss) {
        this.boss = boss;
    }

    void skipStartBoosts() {
        usedStartBoosts = true;
    }

    void allowStartBoosts() {
        usedStartBoosts = false;
    }

    void restartIdleTime() {
        idleTicks = 0;
    }

    @Nullable UUID getAimedPlayer() {
        return aimedPlayer;
    }

    void tick() {
        if (boss.trainers.isEmpty()) {
            idleTicks = 0;
            return;
        }
        boolean isIdle = boss.getActiveTrainers().stream().noneMatch(BossTrainer::isBusy);
        idleTicks = isIdle ? idleTicks + 1 : 0;

        Set<String> states = readTurnStates();
        boolean isHeld = states.contains("held");
        boolean isChoosing = states.contains("wait");
        boolean isDone = states.contains("done");
        boss.hud.updateWaitHints(boss.isPaused() || !isIdle || isHeld || isChoosing || isDone);
        if (boss.isPaused() || idleTicks < SETTLE_TICKS) return;

        if (boss.getPhase() == Boss.Phase.FIGHT && checkHpGoals(isHeld)) return;
        if (isChoosing) return;
        if (isHeld) runStep();
        else if (isDone) finish();
        else if (isEveryoneReady()) start();
    }

    private Set<String> readTurnStates() {
        Map<String, String[]> states = ShowdownPool.getBattleStates(boss.id);
        Set<String> foundStates = new HashSet<>();
        for (BossTrainer trainer : boss.getActiveTrainers()) {
            String battleId = trainer.getBattleId();
            if (!states.containsKey(battleId)) continue;
            String[] state = states.get(battleId);
            if (state.length > 3) {
                Wormholes.LOGGER.error("[boss] Showdown failed in {}'s battle: {}", trainer.name, ShowdownPool.call("takeError", battleId));
                trainer.battle.stop();
            } else {
                foundStates.add(state[1]);
            }
        }
        return foundStates;
    }

    private boolean checkHpGoals(boolean isHeld) {
        BossDef.Form nextForm = boss.forms.findNext();
        if (nextForm != null && isHeld) {
            // The boss doesn't get its move anymore but the trainers' ones still play before it changes
            ShowdownPool.call("cancel", boss.id, false);
            runStep();
            return true;
        }
        if (nextForm != null) {
            boss.changeForm(nextForm);
            return true;
        }
        if (!boss.health.isLowEnoughToCatch()) return false;
        boss.defeat();
        return true;
    }

    private boolean isEveryoneReady() {
        if (boss.gate.isClosed()) return false;
        List<BossTrainer> active = boss.getActiveTrainers();
        return !active.isEmpty() && active.stream().allMatch(trainer -> trainer.bossActor.isReady() && trainer.hasPicked());
    }

    private void start() {
        if (!usedStartBoosts && boss.getPhase() == Boss.Phase.FIGHT) {
            usedStartBoosts = true;
            boss.powerUp(boss.def.boosts);
        }
        boss.moves.choose();
    }

    private void runStep() {
        String step = ShowdownPool.call("step", boss.id);
        aimedPlayer = findAimedPlayer(step);
        idleTicks = 0;
        Wormholes.LOGGER.debug("[boss] {} step {} ({}/{} HP)", boss.getNameText(), step, boss.hp, boss.health.maxHp);
    }

    // A step is battle:move:id:boss, with more of them behind commas if the move hits everyone
    private @Nullable UUID findAimedPlayer(String step) {
        String[] parts = step.split(":");
        boolean isBossMove = !step.contains(",") && parts.length >= 4 && parts[1].equals("move") && parts[3].equals("boss");
        if (!isBossMove || !SINGLE_TARGET_TYPES.contains(ShowdownPool.call("getTarget", parts[2]))) return null;
        return boss.getActiveTrainers().stream().filter(trainer -> trainer.getBattleId().equals(parts[0])).findFirst()
                .map(trainer -> trainer.player).orElse(null);
    }

    private void finish() {
        boss.moves.updateUltimate();
        aimedPlayer = null;
        ShowdownPool.call("finish", boss.id);
        idleTicks = 0;
        Wormholes.LOGGER.debug("[boss] {} round over ({}/{} HP, stages {})", boss.getNameText(), boss.hp, boss.health.maxHp,
                boss.statStages);
    }
}
