package dev.hyperspacewormholes.wormholes.boss;

import com.cobblemon.mod.common.api.battles.model.PokemonBattle;
import com.cobblemon.mod.common.api.battles.model.actor.BattleActor;
import com.cobblemon.mod.common.api.battles.model.ai.BattleAI;
import com.cobblemon.mod.common.battles.*;
import com.cobblemon.mod.common.battles.actor.PokemonBattleActor;
import com.cobblemon.mod.common.battles.pokemon.BattlePokemon;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.cobblemon.mod.common.exception.IllegalActionChoiceException;
import dev.hyperspacewormholes.wormholes.Wormholes;
import java.util.*;
import kotlin.Pair;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

public final class BossActor extends PokemonBattleActor {
    private final BattleAI ai;
    boolean isWaiting;
    boolean hasUnevenSides;
    int trainerSlots = 1;
    @Nullable BattleAI waveAi;

    BossActor(BattlePokemon pokemon, float fleeDistance, BattleAI ai) {
        super(pokemon.getUuid(), pokemon, fleeDistance, ai);
        this.ai = ai;
    }

    @Override
    public void onChoiceRequested() {
        if (waveAi == null) isWaiting = true;
        else chooseForWave();
    }

    private void chooseForWave() {
        ShowdownActionRequest request = getRequest();
        if (request == null) return;
        List<ShowdownActionResponse> chosen;
        try {
            chosen = request.iterate(getActivePokemon(),
                    (active, moveset, forceSwitch) -> waveAi.choose(active, getBattle(), getSide(), moveset, forceSwitch));
        } catch (RuntimeException e) {
            // The AI trips over a Legendary it hasn't seen yet. Passing would leave Showdown waiting forever, default doesn't
            Wormholes.LOGGER.warn("[wave] the AI failed to choose: {}", e.toString());
            chosen = request.iterate(getActivePokemon(), (active, moveset, forceSwitch) -> new DefaultActionResponse());
        }
        setActionResponses(chosen);
    }

    // Hidden while Legendaries are out or a fainted one would get recalled to the boss. Once they're all down it has
    // to be back because Cobblemon needs it to send out the trainer's next Pokemon
    @Override
    public @Nullable PokemonEntity getEntity() {
        boolean isAway = waveAi != null && getActivePokemon().stream().anyMatch(slot -> slot.getBattlePokemon() != null);
        return isAway ? null : super.getEntity();
    }

    // Always the boss even while it's away. Cobblemon thinks you fled if there's no position
    @Override
    public @Nullable Pair<ServerLevel, Vec3> getWorldAndPosition() {
        PokemonEntity boss = getPokemon().getEntity();
        if (boss == null) return null;
        return new Pair<>((ServerLevel) boss.level(), boss.position());
    }

    private static List<BossActor> findUneven(PokemonBattle battle) {
        List<BossActor> found = new ArrayList<>();
        for (BattleActor actor : battle.getSide2().getActors()) {
            if (actor instanceof BossActor boss && boss.hasUnevenSides) found.add(boss);
        }
        return found;
    }

    // They start as double battles. The extra slots have to go before Showdown sends anything that names them
    public static void fitSlots(PokemonBattle battle) {
        for (BossActor boss : findUneven(battle)) {
            trimSlots(boss, 1);
            for (BattleActor trainer : battle.getSide1().getActors()) trimSlots(trainer, boss.trainerSlots);
        }
    }

    static void trimSlots(BattleActor actor, int keep) {
        while (actor.getActivePokemon().size() > keep) actor.getActivePokemon().removeLast();
    }

    // Cobblemon can't work out who's opposite when the sides are uneven
    public static @Nullable ActiveBattlePokemon findOpposite(ActiveBattlePokemon active) {
        List<ActiveBattlePokemon> foes = active.getActor().getSide().getOppositeSide().getActivePokemon();
        if (foes.isEmpty() || findUneven(active.getActor().getBattle()).isEmpty()) return null;
        return foes.stream().filter(foe -> foe.getBattlePokemon() != null).findFirst().orElse(foes.getFirst());
    }

    boolean isReady() {
        ShowdownActionRequest request = getRequest();
        if (!isWaiting || request == null || request.getWait() || getActivePokemon().isEmpty()) return false;
        boolean canMove = request.getActive() != null && !request.getActive().isEmpty();
        return canMove && request.getForceSwitch().stream().noneMatch(forced -> forced);
    }

    String getFoePnx() {
        List<ActiveBattlePokemon> foes = getSide().getOppositeSide().getActivePokemon();
        return foes.stream().filter(foe -> foe.getBattlePokemon() != null && foe.getBattlePokemon().getHealth() > 0).findFirst()
                .orElse(foes.getFirst()).getPNX();
    }

    ShowdownActionResponse chooseMove() {
        ShowdownMoveset moveset = getRequest().getActive().getFirst();
        ShowdownActionResponse chosen = PassActionResponse.INSTANCE;
        try {
            chosen = ai.choose(getActivePokemon().getFirst(), getBattle(), getSide(), moveset, false);
        } catch (RuntimeException e) {
            Wormholes.LOGGER.warn("[boss] the boss AI failed to choose, using its first usable move", e);
        }
        if (chosen instanceof MoveActionResponse move) {
            return move.getGimmickID() == null ? move : useMove(move.getMoveName(), false);
        }
        for (InBattleMove move : moveset.getMoves()) {
            if (move.canBeUsed()) return useMove(move.getId(), false);
        }
        return chosen;
    }

    ShowdownActionResponse useMove(String move, boolean zMove) {
        ShowdownMoveset moveset = getRequest().getActive().getFirst();
        List<InBattleGimmickMove> zMoves = Objects.requireNonNullElse(moveset.getCanZMove(), List.of());
        for (int i = 0; i < moveset.getMoves().size(); i++) {
            InBattleMove inBattleMove = moveset.getMoves().get(i);
            if (!inBattleMove.getId().equals(move)) continue;
            boolean canUseZMove = i < zMoves.size() && zMoves.get(i) != null && !zMoves.get(i).getDisabled();
            if (zMove && canUseZMove) return new MoveActionResponse(move, getFoePnx(), ShowdownMoveset.Gimmick.Z_POWER.getId());

            // Showdown won't take a target for moves that hit everyone
            String target = null;
            if (inBattleMove.getTargets(getActivePokemon().getFirst()) != null) target = getFoePnx();
            if (!zMove && inBattleMove.canBeUsed()) return new MoveActionResponse(move, target, null);
        }
        return PassActionResponse.INSTANCE;
    }

    void respond(ShowdownActionResponse response) {
        isWaiting = false;
        try {
            setActionResponses(List.of(response));
        } catch (IllegalActionChoiceException e) {
            Wormholes.LOGGER.warn("[boss] Showdown would refuse {}, passing instead", response);
            setActionResponses(List.of(PassActionResponse.INSTANCE));
        }
    }
}
