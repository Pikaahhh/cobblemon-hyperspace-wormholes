package dev.hyperspacewormholes.wormholes.boss;

import com.cobblemon.mod.common.battles.*;
import dev.hyperspacewormholes.wormholes.Wormholes;
import java.util.*;
import java.util.function.Function;
import org.jetbrains.annotations.Nullable;

// The boss gets one attack a round. It goes at whoever it hurts the most and passes in all the other battles, unless the move
// hits everyone
final class BossMoves {
    private static final int STRUCK_TICKS = 40;
    private static final double STATUS_SCORE = 0.3;

    private final Boss boss;
    private @Nullable UUID struckPlayer;
    private @Nullable UUID lastAttacked;
    private int struckTick;
    private boolean ultimateAdded;

    BossMoves(Boss boss) {
        this.boss = boss;
    }

    void choose() {
        if (boss.getPhase() != Boss.Phase.FIGHT) {
            send(Map.of());
            return;
        }
        BossDef.Ultimate ultimate = boss.forms.getUltimate();
        if (!canUseUltimate(ultimate) || !useUltimate(ultimate)) attack();
    }

    private boolean canUseUltimate(@Nullable BossDef.Ultimate ultimate) {
        if (ultimate == null || boss.getPhase() != Boss.Phase.FIGHT) return false;
        if (!boss.ultimateUsed) return boss.hp <= ultimate.hpBelow() * boss.health.maxHp;
        boolean canUseAgain = boss.canUseUltimateAgain() && ultimate.hardAgainBelow() > 0;
        return canUseAgain && boss.hp <= ultimate.hardAgainBelow() * boss.health.maxHp;
    }

    private boolean useUltimate(BossDef.Ultimate ultimate) {
        Map<BossTrainer, ShowdownActionResponse> uses = chooseForAll(actor -> actor.useMove(ultimate.move(), ultimate.zMove()));
        if (uses.isEmpty()) {
            Wormholes.LOGGER.warn("[boss] {} can't use its ultimate {} in any battle", boss.getNameText(), ultimate.move());
            return false;
        }
        boss.markUltimateUsed();
        ShowdownPool.call("hitEveryone", boss.id, false);
        send(uses);
        markStruck(uses.keySet().iterator().next());
        Wormholes.LOGGER.debug("[boss] {} uses its ultimate {} ({}/{} HP)", boss.getNameText(), ultimate.move(),
                boss.hp, boss.health.maxHp);
        return true;
    }

    private void attack() {
        List<BossTrainer> order = new ArrayList<>(boss.getActiveTrainers());
        // Starts after whoever it attacked last. That way a tie goes to someone else
        Collections.rotate(order, -1 - order.indexOf(boss.findTrainer(lastAttacked)));
        BossTrainer target = null;
        MoveActionResponse attack = null;
        double bestScore = -1;
        for (BossTrainer trainer : order) {
            if (!(trainer.bossActor.chooseMove() instanceof MoveActionResponse plan)) continue;
            double damage = ShowdownPool.getDamageScore(trainer.getBattleId(), plan.getMoveName());
            double score = damage > 0 ? damage : STATUS_SCORE;
            if (score <= bestScore + 1e-6) continue;
            target = trainer;
            attack = plan;
            bestScore = score;
        }
        if (target == null) {
            send(Map.of());
            return;
        }

        String move = attack.getMoveName();
        Map<BossTrainer, ShowdownActionResponse> uses = new LinkedHashMap<>();
        boolean hitsEveryone = order.size() > 1 && ShowdownPool.call("getTarget", move).startsWith("allAdjacent");
        if (hitsEveryone) uses = chooseForAll(actor -> actor.useMove(move, false));
        uses.put(target, attack);
        if (hitsEveryone) ShowdownPool.call("hitEveryone", boss.id, uses.size() > 1);
        lastAttacked = target.player;
        markStruck(target);
        Wormholes.LOGGER.debug("[boss] {} attacks {} with {} in {} battles", boss.getNameText(), target.name, move, uses.size());
        send(uses);
    }

    private Map<BossTrainer, ShowdownActionResponse> chooseForAll(Function<BossActor, ShowdownActionResponse> choice) {
        Map<BossTrainer, ShowdownActionResponse> uses = new LinkedHashMap<>();
        for (BossTrainer trainer : boss.getActiveTrainers()) uses.put(trainer, choice.apply(trainer.bossActor));
        uses.values().removeIf(use -> use == PassActionResponse.INSTANCE);
        return uses;
    }

    private void send(Map<BossTrainer, ShowdownActionResponse> uses) {
        for (BossTrainer trainer : boss.getActiveTrainers()) {
            trainer.bossActor.respond(uses.getOrDefault(trainer, PassActionResponse.INSTANCE));
        }
    }

    private void markStruck(BossTrainer trainer) {
        struckPlayer = trainer.player;
        struckTick = boss.getTicks();
    }

    @Nullable BossTrainer findCurrentTarget() {
        BossTrainer struck = boss.findTrainer(struckPlayer);
        if (struck == null || boss.getTicks() - struckTick > STRUCK_TICKS && !struck.wasBusy) return boss.findTrainer(lastAttacked);
        return struck;
    }

    boolean wasAttackedLast(BossTrainer trainer) {
        return trainer.player.equals(lastAttacked);
    }

    // Showdown only lets it use moves it has. The ultimate gets added once it's allowed to use it
    void updateUltimate() {
        BossDef.Ultimate ultimate = boss.forms.getUltimate();
        boolean shouldAdd = canUseUltimate(ultimate) && !boss.forms.getMoves().contains(ultimate.move());
        if (shouldAdd != ultimateAdded) ShowdownPool.call("setExtraMove", boss.id, shouldAdd ? ultimate.move() : "");
        ultimateAdded = shouldAdd;
    }

    void forgetUltimate() {
        ultimateAdded = false;
    }
}
