package dev.hyperspacewormholes.wormholes.boss;

import com.cobblemon.mod.common.api.battles.model.PokemonBattle;
import com.cobblemon.mod.common.api.battles.model.actor.BattleActor;
import com.cobblemon.mod.common.api.battles.model.ai.BattleAI;
import com.cobblemon.mod.common.battles.ActiveBattlePokemon;
import com.cobblemon.mod.common.battles.DefaultActionResponse;
import com.cobblemon.mod.common.battles.InBattleGimmickMove;
import com.cobblemon.mod.common.battles.InBattleMove;
import com.cobblemon.mod.common.battles.MoveActionResponse;
import com.cobblemon.mod.common.battles.PassActionResponse;
import com.cobblemon.mod.common.battles.ShowdownActionRequest;
import com.cobblemon.mod.common.battles.ShowdownActionResponse;
import com.cobblemon.mod.common.battles.ShowdownMoveset;
import com.cobblemon.mod.common.battles.actor.PokemonBattleActor;
import com.cobblemon.mod.common.battles.pokemon.BattlePokemon;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.cobblemon.mod.common.exception.IllegalActionChoiceException;
import dev.hyperspacewormholes.wormholes.Wormholes;
import kotlin.Pair;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** The boss's side in one trainer's battle. It waits for every trainer's choice (Boss.round) before it picks a move. */
public final class BossActor extends PokemonBattleActor {
    private final BattleAI ai;
    boolean waiting, wave, lopsided;
    int trainerSlots = 1;
    @Nullable BattleAI waveAi;

    BossActor(BattlePokemon pokemon, float fleeDistance, BattleAI ai) {
        super(pokemon.getUuid(), pokemon, fleeDistance, ai);
        this.ai = ai;
    }

    @Override
    public void onChoiceRequested() {
        if (!wave) {
            waiting = true;
            return;
        }
        ShowdownActionRequest request = getRequest();
        if (request == null || waveAi == null) return;
        List<ShowdownActionResponse> chosen;
        try {
            chosen = request.iterate(getActivePokemon(), (active, moveset, forceSwitch) -> waveAi.choose(active, getBattle(), getSide(), moveset, forceSwitch));
        } catch (RuntimeException e) {
            // its tracker doesn't know a legendary on its first turn. Showdown takes no pass from a Pokemon that
            // can move and would wait forever, so use default, which settles every slot
            Wormholes.LOGGER.warn("[wave] the AI failed to choose: {}", e.toString());
            chosen = request.iterate(getActivePokemon(), (active, moveset, forceSwitch) -> new DefaultActionResponse());
        }
        setActionResponses(chosen);
    }

    /**
     * None while a wave fights, or a fainted legendary would be recalled to it. Once they're all down it has to
     * be back: a trainer's next send-out looks for an actor with an entity, and throws without one.
     */
    @Override
    public @Nullable PokemonEntity getEntity() {
        if (wave) {
            for (ActiveBattlePokemon slot : getActivePokemon()) if (slot.getBattlePokemon() != null) return null;
        }
        return super.getEntity();
    }

    /** Without a position, PokemonBattle.checkFlee calls the battle fled. */
    @Override
    public @Nullable Pair<ServerLevel, Vec3> getWorldAndPosition() {
        PokemonEntity boss = getPokemon().getEntity();
        return boss == null ? null : new Pair<>((ServerLevel) boss.level(), boss.position());
    }

    /** Has to run before Showdown sends anything that names the slots (WaveSlotsMixin). */
    public static void fitSlots(PokemonBattle battle) {
        for (BattleActor actor : battle.getSide2().getActors()) {
            if (!(actor instanceof BossActor boss) || !boss.lopsided) continue;
            slots(boss, 1);
            for (BattleActor trainer : battle.getSide1().getActors()) slots(trainer, boss.trainerSlots);
        }
    }

    /** Null unless the fight is lopsided. */
    public static @Nullable ActiveBattlePokemon opposite(ActiveBattlePokemon active) {
        List<ActiveBattlePokemon> foes = active.getActor().getSide().getOppositeSide().getActivePokemon();
        for (BattleActor actor : active.getActor().getBattle().getSide2().getActors()) {
            if (!(actor instanceof BossActor boss) || !boss.lopsided || foes.isEmpty()) continue;
            for (ActiveBattlePokemon foe : foes) if (foe.getBattlePokemon() != null) return foe;
            return foes.getFirst();
        }
        return null;
    }

    private static void slots(BattleActor actor, int keep) {
        List<ActiveBattlePokemon> slots = actor.getActivePokemon();
        while (slots.size() > keep) slots.removeLast();
    }

    boolean ready() {
        ShowdownActionRequest request = getRequest();
        return waiting && request != null && !request.getWait() && request.getActive() != null && !request.getActive().isEmpty()
                && !getActivePokemon().isEmpty() && request.getForceSwitch().stream().noneMatch(b -> b);
    }

    @Nullable ShowdownMoveset moveset() {
        ShowdownActionRequest request = getRequest();
        return request == null || request.getActive() == null || request.getActive().isEmpty() ? null : request.getActive().getFirst();
    }

    @Nullable String foe() {
        List<ActiveBattlePokemon> foes = getSide().getOppositeSide().getActivePokemon();
        for (ActiveBattlePokemon foe : foes) {
            if (foe.getBattlePokemon() != null && foe.getBattlePokemon().getHealth() > 0) return foe.getPNX();
        }
        return foes.isEmpty() ? null : foes.getFirst().getPNX();
    }

    ShowdownActionResponse plan() {
        ShowdownMoveset moveset = moveset();
        if (moveset == null) return PassActionResponse.INSTANCE;
        ShowdownActionResponse chosen;
        try {
            chosen = ai.choose(getActivePokemon().getFirst(), getBattle(), getSide(), moveset, false);
        } catch (RuntimeException e) {
            Wormholes.LOGGER.warn("[boss] the boss AI failed to choose, using its first usable move", e);
            chosen = null;
        }
        if (chosen instanceof MoveActionResponse move) {
            if (move.getGimmickID() != null) return new MoveActionResponse(move.getMoveName(), move.getTargetPnx(), null);
            return move;
        }
        for (InBattleMove move : moveset.getMoves()) {
            if (move.canBeUsed()) return new MoveActionResponse(move.getId(), foe(), null);
        }
        return chosen != null ? chosen : PassActionResponse.INSTANCE;
    }

    @Nullable ShowdownActionResponse ultimate(String move, boolean zMove) {
        ShowdownMoveset moveset = moveset();
        if (moveset == null) return null;
        List<InBattleMove> moves = moveset.getMoves();
        List<InBattleGimmickMove> zMoves = moveset.getCanZMove();
        for (int i = 0; i < moves.size(); i++) {
            if (!moves.get(i).getId().equals(move)) continue;
            if (zMove && zMoves != null && i < zMoves.size() && zMoves.get(i) != null && !zMoves.get(i).getDisabled()) {
                return new MoveActionResponse(move, foe(), ShowdownMoveset.Gimmick.Z_POWER.getId());
            }
            if (!zMove && moves.get(i).canBeUsed()) return new MoveActionResponse(move, foe(), null);
        }
        return null;
    }

    @Nullable ShowdownActionResponse use(String move) {
        ShowdownMoveset moveset = moveset();
        if (moveset == null) return null;
        for (InBattleMove known : moveset.getMoves()) {
            if (known.getId().equals(move) && known.canBeUsed()) return new MoveActionResponse(move, null, null);
        }
        return null;
    }

    void decide(ShowdownActionResponse response) {
        waiting = false;
        try {
            setActionResponses(List.of(response));
        } catch (IllegalActionChoiceException e) {
            Wormholes.LOGGER.warn("[boss] Showdown would refuse {}, passing instead", response);
            setActionResponses(List.of(PassActionResponse.INSTANCE));
        }
    }
}
