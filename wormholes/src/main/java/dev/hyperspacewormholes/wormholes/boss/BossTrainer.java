package dev.hyperspacewormholes.wormholes.boss;

import com.cobblemon.mod.common.Cobblemon;
import com.cobblemon.mod.common.api.battles.model.PokemonBattle;
import com.cobblemon.mod.common.api.battles.model.ai.BattleAI;
import com.cobblemon.mod.common.battles.ActiveBattlePokemon;
import com.cobblemon.mod.common.battles.actor.PlayerBattleActor;
import com.cobblemon.mod.common.battles.ai.StrongBattleAI;
import com.cobblemon.mod.common.battles.pokemon.BattlePokemon;
import com.cobblemon.mod.common.pokemon.Pokemon;
import com.cobblemon.mod.common.pokemon.activestate.SentOutState;
import dev.hyperspacewormholes.wormholes.network.*;
import java.util.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import org.apache.commons.lang3.ObjectUtils;
import org.jetbrains.annotations.Nullable;

final class BossTrainer {
    final UUID player;
    final String name;
    final Pokemon bossCopy;
    final BossActor bossActor;
    final PlayerBattleActor playerActor;
    final HpBar bar = new HpBar();
    @Nullable PokemonBattle battle;
    @Nullable BossHudPayload shownHud;
    @Nullable BossAlliesPayload shownAllies;
    int shownHp = -1;
    int shownWait;
    boolean wasBusy;
    boolean isWatching;
    boolean turnHeld;
    private BattlePokemon lastSentOut;

    private BossTrainer(ServerPlayer player, Pokemon bossCopy, BossActor bossActor, PlayerBattleActor playerActor) {
        this.player = player.getUUID();
        this.name = player.getName().getString();
        this.bossCopy = bossCopy;
        this.bossActor = bossActor;
        this.playerActor = playerActor;
        this.lastSentOut = playerActor.getPokemonList().getFirst();
    }

    static BossTrainer create(Boss boss, ServerPlayer player, List<BattlePokemon> team, int healthyCount) {
        Pokemon bossCopy = boss.entity.getPokemon().clone(true, player.registryAccess());
        bossCopy.setState(new SentOutState(boss.entity));
        Bosses.trackPokemon(bossCopy, boss);
        Bosses.linkCopy(bossCopy, boss.entity);

        PlayerBattleActor playerActor = new PlayerBattleActor(player.getUUID(), team);
        playerActor.setBattleTheme(ObjectUtils.firstNonNull(boss.forms.getMusic(), boss.entity.getBattleTheme()));

        Boss.Rules rules = boss.rules;
        BattleAI ai = rules.getBattleAI(new StrongBattleAI(boss.def.aiSkill >= 0 ? boss.def.aiSkill : BossConfig.get().aiSkill));
        float fleeDistance = rules.getFleeDistance(Cobblemon.INSTANCE.getConfig().getDefaultFleeDistance());
        BattlePokemon bossPokemon = new BattlePokemon(bossCopy, bossCopy, new ArrayList<>(), new ArrayList<>());
        BossActor bossActor = new BossActor(bossPokemon, fleeDistance, ai);
        bossActor.hasUnevenSides = rules.hasUnevenSides();
        if (bossActor.hasUnevenSides) bossActor.trainerSlots = Mth.clamp(Math.min(rules.getTrainerSlots(player), healthyCount), 1, 2);
        return new BossTrainer(player, bossCopy, bossActor, playerActor);
    }

    static void forgetCopy(Pokemon copy) {
        ShowdownPool.call("removeMember", copy.getUuid().toString());
        Bosses.forgetPokemon(copy);
    }

    boolean isInBattle() {
        return battle != null && !battle.getEnded();
    }

    boolean hasStarted() {
        return battle.getStarted() && battle.getTurn() >= 1;
    }

    boolean hasPicked() {
        return !playerActor.getMustChoose() && !playerActor.getResponses().isEmpty();
    }

    boolean isBusy() {
        return !battle.getDispatches().isEmpty() || !battle.getDispatchResult().canProceed();
    }

    String getBattleId() {
        return battle.getBattleId().toString();
    }

    // There's nothing out between one fainting and the next one coming in
    BattlePokemon getLastSentOut() {
        playerActor.getActivePokemon().stream().map(ActiveBattlePokemon::getBattlePokemon).filter(Objects::nonNull).findFirst()
                .ifPresent(pokemon -> lastSentOut = pokemon);
        return lastSentOut;
    }

    @Nullable Entity getSentOutPokemon() {
        return Bosses.getSentOut(playerActor).stream().findFirst().map(BattlePokemon::getEntity).orElse(null);
    }
}
