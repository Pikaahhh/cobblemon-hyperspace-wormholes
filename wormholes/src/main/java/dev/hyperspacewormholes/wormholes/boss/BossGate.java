package dev.hyperspacewormholes.wormholes.boss;

// Holds back the move menus until everyone's finished watching. Cobblemon ignores any move sent without one
final class BossGate {
    private static final int LIMIT = 200;

    private final Boss boss;
    private int ticksLeft;

    BossGate(Boss boss) {
        this.boss = boss;
    }

    void close() {
        if (boss.getActiveTrainers().size() < 2) return;
        ticksLeft = LIMIT;
        for (BossTrainer trainer : boss.trainers) {
            trainer.isWatching = true;
            trainer.turnHeld = false;
        }
    }

    boolean isClosed() {
        return ticksLeft > 0;
    }

    void tick() {
        if (!isClosed()) return;
        ticksLeft--;
        if (boss.getActiveTrainers().stream().allMatch(BossGate::isReady)) ticksLeft = 0;
        if (isClosed()) return;
        for (BossTrainer trainer : boss.getActiveTrainers()) {
            if (!trainer.turnHeld) continue;
            trainer.turnHeld = false;
            // The boss's side has to wait too. Once it's picked Cobblemon sends off the turn without the trainer's move
            trainer.playerActor.turn();
            trainer.bossActor.turn();
        }
    }

    private static boolean isReady(BossTrainer trainer) {
        return !trainer.isWatching && (trainer.turnHeld || trainer.playerActor.getMustChoose() || trainer.hasPicked());
    }
}
