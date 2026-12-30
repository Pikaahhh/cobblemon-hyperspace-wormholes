package dev.hyperspacewormholes.wormholes.boss;

import com.cobblemon.mod.common.api.battles.model.PokemonBattle;
import java.util.*;
import net.minecraft.network.chat.Component;

final class BossChat {
    private static final int ECHO_TICKS = 30;

    private record Line(PokemonBattle from, Component message, String text, int sentAt, Set<UUID> sentTo) {}

    private final Boss boss;
    private final List<Line> recentLines = new ArrayList<>();

    BossChat(Boss boss) {
        this.boss = boss;
    }

    void addLine(PokemonBattle battle, Component message) {
        recentLines.add(new Line(battle, message, message.getString(), boss.getTicks(), new HashSet<>()));
    }

    // Waits a bit first because the other battles might say the same thing themselves
    void tick() {
        for (Line line : recentLines) {
            if (boss.getTicks() - line.sentAt != ECHO_TICKS) continue;
            for (BossTrainer trainer : boss.getActiveTrainers()) {
                if (trainer.battle == line.from || hasSeen(trainer, line)) continue;
                Bosses.sendOwnUpdate(() -> trainer.playerActor.sendMessage(line.message));
                line.sentTo.add(trainer.player);
            }
        }
        recentLines.removeIf(line -> boss.getTicks() - line.sentAt > 2 * ECHO_TICKS);
    }

    private boolean hasSeen(BossTrainer trainer, Line line) {
        for (Line other : recentLines) {
            if (other == line || !other.text.equals(line.text)) continue;
            if (Math.abs(other.sentAt - line.sentAt) > ECHO_TICKS) continue;
            if (other.from == trainer.battle || other.sentTo.contains(trainer.player)) return true;
        }
        return false;
    }
}
