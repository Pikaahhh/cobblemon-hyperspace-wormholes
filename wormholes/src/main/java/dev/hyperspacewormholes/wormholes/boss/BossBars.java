package dev.hyperspacewormholes.wormholes.boss;

import com.cobblemon.mod.common.api.battles.interpreter.BattleContext;
import com.cobblemon.mod.common.api.battles.model.actor.BattleActor;
import com.cobblemon.mod.common.battles.ActiveBattlePokemon;
import com.cobblemon.mod.common.battles.pokemon.BattlePokemon;
import com.cobblemon.mod.common.net.messages.client.battle.BattleHealthChangePacket;
import com.cobblemon.mod.common.pokemon.Pokemon;
import com.cobblemon.mod.common.pokemon.status.PersistentStatusContainer;
import dev.hyperspacewormholes.wormholes.network.BossHudPayload;
import java.util.*;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;

// The battles don't run in sync, so every trainer has their own bar
final class BossBars {
    private final Boss boss;

    BossBars(Boss boss) {
        this.boss = boss;
    }

    void tick() {
        updateBars();
        sendHealth();
        updateBossBar();
    }

    private void updateBars() {
        float target = Mth.clamp(boss.health.shownHp / (float) boss.health.maxHp, 0f, 1f);
        for (BossTrainer trainer : boss.getActiveTrainers()) {
            if (trainer.hasStarted()) trainer.bar.catchUp(target, trainer.isBusy());
            else trainer.bar.set(target);
        }
    }

    void onHealthShown(BattleActor source, BattleHealthChangePacket ally, Object opponent) {
        for (BossTrainer trainer : boss.trainers) {
            if (source != trainer.bossActor) continue;
            if (boss.getWave() != null) boss.getWave().onHealthShown(trainer, ally, opponent);
            else trainer.bar.onHit(ally, opponent, boss.health.maxHp);
        }
    }

    void sendHealth() {
        if (boss.getWave() != null) return;
        int maxHp = boss.health.maxHp;
        for (BossTrainer trainer : boss.getActiveTrainers()) {
            if (!trainer.hasStarted()) continue;
            trainer.wasBusy = trainer.isBusy();
            float progress = trainer.bar.progress;
            int seen = progress < 0 ? boss.health.shownHp : Mth.clamp(Math.round(progress * maxHp), 1, maxHp);
            if (trainer.shownHp == seen) continue;
            ActiveBattlePokemon active = trainer.bossActor.getActivePokemon().getFirst();
            if (active.getBattlePokemon() == null) continue;
            trainer.shownHp = seen;
            BattleHealthChangePacket bossPacket = new BattleHealthChangePacket(active.getPNX(), seen, (float) maxHp);
            BattleHealthChangePacket trainerPacket = new BattleHealthChangePacket(active.getPNX(), seen / (float) maxHp, null);
            Bosses.sendOwnUpdate(() -> trainer.battle.sendSidedUpdate(trainer.bossActor, bossPacket, trainerPacket, false));
        }
    }

    void resendHealth() {
        for (BossTrainer trainer : boss.trainers) trainer.shownHp = -1;
    }

    private void updateBossBar() {
        if (boss.getWave() != null) {
            boss.trainers.forEach(this::hideBossBar);
            return;
        }
        String name = boss.forms.getShownName();
        int level = boss.entity.getPokemon().getLevel();
        for (BossTrainer trainer : boss.getActiveTrainers()) {
            BossHudPayload shown = new BossHudPayload(boss.entity.getId(), name, level, trainer.bar.progress, boss.statStages, true,
                    getStatusText(trainer));
            if (!shown.equals(trainer.shownHud) && Boss.sendPacket(boss.getPlayer(trainer), shown)) trainer.shownHud = shown;
        }
    }

    private static String getStatusText(BossTrainer trainer) {
        PersistentStatusContainer container = trainer.bossCopy.getStatus();
        String status = container == null ? "" : container.getStatus().getShowdownName();
        BattlePokemon bossPokemon = trainer.bossActor.getPokemonList().getFirst();
        Collection<BattleContext> volatiles = bossPokemon.getContextManager().get(BattleContext.Type.VOLATILE);
        if (volatiles == null || volatiles.stream().noneMatch(each -> "confusion".equals(each.getId()))) return status;
        if (status.isEmpty()) return "confusion";
        return status + ",confusion";
    }

    void updateWaitHints(boolean isPlaying) {
        boolean isWaiting = !isPlaying && boss.getActiveTrainers().stream().anyMatch(trainer -> !trainer.hasPicked());
        for (BossTrainer trainer : boss.getActiveTrainers()) {
            int state = isWaiting && trainer.hasPicked() ? BossWaitPayload.PICKS : BossWaitPayload.NONE;
            if (boss.gate.isClosed()) state = BossWaitPayload.PLAYERS;
            boolean isNew = state != trainer.shownWait;
            if (isNew && Boss.sendPacket(boss.getPlayer(trainer), new BossWaitPayload(state))) trainer.shownWait = state;
        }
    }

    void clear(BossTrainer trainer) {
        if (trainer.shownWait != BossWaitPayload.NONE) {
            Boss.sendPacket(boss.getPlayer(trainer), new BossWaitPayload(BossWaitPayload.NONE));
        }
        hideBossBar(trainer);
    }

    private void hideBossBar(BossTrainer trainer) {
        if (trainer.shownHud == null) return;
        Boss.sendPacket(boss.getPlayer(trainer), createEmpty(boss.entity));
        trainer.shownHud = null;
    }

    static BossHudPayload createEmpty(Entity entity) {
        return new BossHudPayload(entity.getId(), "", 0, 0f, Map.of(), false, "");
    }

    static String getNameKey(Pokemon pokemon) {
        Component name = pokemon.getSpecies().getTranslatedName();
        if (name.getContents() instanceof TranslatableContents translatable) return translatable.getKey();
        return name.getString();
    }
}
