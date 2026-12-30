package dev.hyperspacewormholes.wormholes.boss;

import com.cobblemon.mod.common.api.pokemon.PokemonProperties;
import com.cobblemon.mod.common.api.pokemon.stats.Stats;
import com.cobblemon.mod.common.battles.*;
import com.cobblemon.mod.common.battles.ai.StrongBattleAI;
import com.cobblemon.mod.common.battles.pokemon.BattlePokemon;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.cobblemon.mod.common.net.messages.client.battle.*;
import com.cobblemon.mod.common.pokemon.Pokemon;
import com.cobblemon.mod.common.pokemon.activestate.SentOutState;
import dev.hyperspacewormholes.wormholes.Wormholes;
import dev.hyperspacewormholes.wormholes.network.BossHudPayload;
import java.util.*;
import java.util.function.Predicate;
import java.util.stream.Stream;

// Legendaries that take the boss's place in the middle of its battles. Switching them in normally would recall the
// real ones. boss.js swaps them without telling Showdown it's a switch
public final class LegendWave {
    private static final int FAINT_TICKS = 60;
    private static final int MAX_FAINT_TICKS = 900;
    private static final int AI_SKILL = 5;

    private final Boss boss;
    private final List<PokemonEntity> legends;
    private final Map<UUID, Fighter> fighters = new LinkedHashMap<>();
    private boolean isClosed;
    private int clearedTicks;

    private record Fighter(BossTrainer trainer, Map<Pokemon, Integer> copies, List<HpBar> bars, BossHudPayload[] shownHuds) {}

    public LegendWave(Boss boss, List<PokemonEntity> legends, int trainers) {
        this.boss = boss;
        this.legends = List.copyOf(legends);
        for (PokemonEntity legend : legends) {
            int max = Math.max(1, legend.getPokemon().getStat(Stats.HP)) * Math.max(1, trainers);
            ShowdownPool.call("setHp", getPoolId(legend), max, max);
            ShowdownPool.call("markAsWave", getPoolId(legend));
        }
        boss.setWave(this);
    }

    private static String getPoolId(PokemonEntity legend) {
        return "wave:" + legend.getUUID();
    }

    private static ShowdownPool.State getState(PokemonEntity legend) {
        return ShowdownPool.readState(getPoolId(legend));
    }

    private void startBattle(BossTrainer trainer) {
        if (fighters.containsKey(trainer.player) || boss.getPlayer(trainer) == null) return;
        if (!trainer.isInBattle() || !trainer.hasStarted() || trainer.isBusy()) return;

        String battleId = trainer.getBattleId();
        if (ShowdownPool.call("isSwitching", battleId).equals("true") || ShowdownPool.call("runSwitches", battleId).equals("true")) return;

        Map<Pokemon, Integer> copies = new LinkedHashMap<>();
        for (int i = 0; i < legends.size(); i++) {
            PokemonEntity legend = legends.get(i);
            if (getState(legend).hp() <= 0) continue;
            Pokemon copy = legend.getPokemon().clone(true, legend.registryAccess());
            PokemonProperties.Companion.parse("uncatchable").apply(copy);
            copy.setState(new SentOutState(legend));
            Bosses.linkCopy(copy, legend);
            ShowdownPool.call("addMember", copy.getUuid().toString(), getPoolId(legend));
            copies.put(copy, i);
        }
        if (copies.isEmpty()) return;

        List<HpBar> bars = Stream.generate(HpBar::new).limit(legends.size()).toList();
        fighters.put(trainer.player, new Fighter(trainer, copies, bars, new BossHudPayload[legends.size()]));
        trainer.bossActor.waveAi = new StrongBattleAI(AI_SKILL);
        sendIn(trainer, copies.keySet().stream().map(copy -> new BattlePokemon(copy, copy, new ArrayList<>(), new ArrayList<>())).toList());
        String layout = ShowdownPool.call("callIn", battleId, BattleRegistry.INSTANCE.packTeam(trainer.bossActor.getPokemonList()));
        String error = ShowdownPool.call("takeError", battleId);
        if (!error.isEmpty()) Wormholes.LOGGER.error("[wave] Showdown couldn't bring the legendaries in: {}", error);
        Wormholes.LOGGER.debug("[wave] {} battles {} legendaries (Showdown {})", trainer.name, copies.size(), layout);
    }

    private void sendIn(BossTrainer trainer, List<BattlePokemon> newPokemon) {
        BossActor actor = trainer.bossActor;
        actor.getPokemonList().clear();
        actor.getPokemonList().addAll(newPokemon);
        List<ActiveBattlePokemon> slots = actor.getActivePokemon();
        while (slots.size() < newPokemon.size()) slots.add(new ActiveBattlePokemon(actor, null));
        BossActor.trimSlots(actor, newPokemon.size());
        Boss.sendPacket(boss.getPlayer(trainer), new BossSlotsPayload(newPokemon.size()));

        for (int i = 0; i < newPokemon.size(); i++) {
            newPokemon.get(i).setActor(actor);
            slots.get(i).setBattlePokemon(newPokemon.get(i));
            String pnx = slots.get(i).getPNX();
            trainer.battle.sendSidedUpdate(actor, new BattleSwitchPokemonPacket(pnx, newPokemon.get(i), true, null),
                    new BattleSwitchPokemonPacket(pnx, newPokemon.get(i), false, null), false);
        }
    }

    public void tick() {
        fighters.values().removeIf(fighter -> {
            if (fighter.trainer.isInBattle()) return false;
            removeFighter(fighter);
            return true;
        });
        if (isCleared()) {
            clearedTicks++;
            if (clearedTicks == 1) fighters.values().forEach(fighter -> ShowdownPool.call("faintWave", fighter.trainer.getBattleId()));
        } else {
            boss.trainers.forEach(this::startBattle);
        }
        fighters.values().forEach(this::updateHuds);
    }

    private void updateHuds(Fighter fighter) {
        for (int i = 0; i < legends.size(); i++) {
            fighter.bars.get(i).catchUp(getState(legends.get(i)).getFraction(), fighter.trainer.isBusy());
            BossHudPayload hud = createHud(legends.get(i), fighter.bars.get(i).progress);
            if (!hud.equals(fighter.shownHuds[i]) && Boss.sendPacket(boss.getPlayer(fighter.trainer), hud)) fighter.shownHuds[i] = hud;
        }
    }

    private static BossHudPayload createHud(PokemonEntity legend, float bar) {
        return new BossHudPayload(legend.getId(), BossBars.getNameKey(legend.getPokemon()), legend.getPokemon().getLevel(), bar,
                getState(legend).getChangedStages(), true, "");
    }

    void onHealthShown(BossTrainer trainer, BattleHealthChangePacket ally, Object opponent) {
        if (!fighters.containsKey(trainer.player)) return;
        Fighter fighter = fighters.get(trainer.player);
        for (ActiveBattlePokemon slot : trainer.bossActor.getActivePokemon()) {
            if (!ally.getPnx().equals(slot.getPNX()) || slot.getBattlePokemon() == null) continue;
            int i = fighter.copies.getOrDefault(slot.getBattlePokemon().getEffectedPokemon(), -1);
            if (i >= 0) fighter.bars.get(i).onHit(ally, opponent, Math.max(1, getState(legends.get(i)).max()));
        }
    }

    void setHpFraction(double fraction) {
        for (PokemonEntity legend : legends) {
            ShowdownPool.State state = getState(legend);
            if (state.hp() > 0) ShowdownPool.call("setHp", getPoolId(legend), (int) Math.round(fraction * state.max()), state.max());
        }
    }

    public boolean isCleared() {
        return legends.stream().allMatch(legend -> getState(legend).hp() <= 0);
    }

    public boolean isSettled() {
        if (!isCleared() || clearedTicks < FAINT_TICKS) return false;
        // Their next Pokemon would get lost and then there's nobody to take a turn with
        if (anyTrainer(t -> ShowdownPool.call("isSwitching", t.getBattleId()).equals("true"))) return false;
        return clearedTicks >= MAX_FAINT_TICKS || !anyTrainer(BossTrainer::isBusy);
    }

    private boolean anyTrainer(Predicate<BossTrainer> test) {
        return fighters.values().stream().map(Fighter::trainer).anyMatch(trainer -> trainer.isInBattle() && test.test(trainer));
    }

    public void finish() {
        for (Fighter fighter : fighters.values()) {
            BossActor actor = fighter.trainer.bossActor;
            if (!fighter.trainer.isInBattle()) continue;
            actor.waveAi = null;
            actor.getResponses().clear(); // One it never sent would be for more slots than the boss has
            sendIn(fighter.trainer, List.of(actor.getPokemon()));
            ShowdownPool.call("sendBack", fighter.trainer.getBattleId());
        }
        close();
    }

    public void close() {
        if (isClosed) return;
        isClosed = true;
        fighters.values().forEach(this::removeFighter);
        fighters.clear();
        for (PokemonEntity legend : legends) ShowdownPool.call("dropPool", getPoolId(legend));
        boss.setWave(null);
    }

    private void removeFighter(Fighter fighter) {
        fighter.copies.keySet().forEach(BossTrainer::forgetCopy);
        for (PokemonEntity legend : legends) Boss.sendPacket(boss.getPlayer(fighter.trainer), BossBars.createEmpty(legend));
    }
}
