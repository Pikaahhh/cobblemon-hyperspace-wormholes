package dev.hyperspacewormholes.wormholes.boss;

import com.cobblemon.mod.common.battles.pokemon.BattlePokemon;
import com.cobblemon.mod.common.pokemon.Pokemon;
import com.cobblemon.mod.common.pokemon.status.PersistentStatusContainer;
import dev.hyperspacewormholes.wormholes.network.BossAlliesPayload;
import dev.hyperspacewormholes.wormholes.network.BossAlliesPayload.Ally;
import java.util.*;
import net.minecraft.server.level.ServerPlayer;

final class BossAllies {
    private static final int MAX_ALLIES = 3;
    private final Boss boss;
    private final List<BossTrainer> fighters = new ArrayList<>();

    BossAllies(Boss boss) {
        this.boss = boss;
    }

    void tick() {
        if (!boss.rules.showsAllies()) return;
        for (BossTrainer trainer : boss.getActiveTrainers()) {
            if (!fighters.contains(trainer)) fighters.add(trainer);
        }
        fighters.removeIf(this::hasLeft);
        List<Ally> everyone = fighters.stream().map(BossAllies::createAlly).toList();
        for (BossTrainer trainer : boss.getActiveTrainers()) {
            List<Ally> allies = everyone.stream().filter(ally -> !ally.player().equals(trainer.player)).limit(MAX_ALLIES).toList();
            BossAlliesPayload shown = new BossAlliesPayload(allies);
            if (!shown.equals(trainer.shownAllies) && Boss.sendPacket(boss.getPlayer(trainer), shown)) trainer.shownAllies = shown;
        }
    }

    void hideFrom(BossTrainer trainer) {
        if (trainer.shownAllies != null) Boss.sendPacket(boss.getPlayer(trainer), new BossAlliesPayload(List.of()));
        trainer.shownAllies = null;
    }

    private boolean hasLeft(BossTrainer trainer) {
        if (trainer.isInBattle()) return false;
        ServerPlayer player = boss.getPlayer(trainer);
        if (player == null || player.level() != boss.level) return true;
        return trainer.playerActor.getPokemonList().stream().anyMatch(pokemon -> pokemon.getHealth() > 0);
    }

    private static Ally createAlly(BossTrainer trainer) {
        BattlePokemon battler = trainer.getLastSentOut();
        Pokemon pokemon = battler.getEffectedPokemon();
        float hp = battler.getHealth() / (float) Math.max(1, battler.getMaxHealth());
        PersistentStatusContainer container = pokemon.getStatus();
        String status = container == null || hp <= 0 ? "" : container.getStatus().getShowdownName();
        return new Ally(trainer.player, trainer.name, pokemon.getSpecies().getResourceIdentifier(), Set.copyOf(pokemon.getAspects()),
                pokemon.getDisplayName(false), pokemon.getLevel(), pokemon.getGender(), hp, status);
    }
}
