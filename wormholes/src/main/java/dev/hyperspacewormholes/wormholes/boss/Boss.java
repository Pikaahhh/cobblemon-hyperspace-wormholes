package dev.hyperspacewormholes.wormholes.boss;

import com.cobblemon.mod.common.api.battles.interpreter.BattleMessage;
import com.cobblemon.mod.common.api.battles.model.PokemonBattle;
import com.cobblemon.mod.common.api.battles.model.ai.BattleAI;
import com.cobblemon.mod.common.api.pokemon.PokemonProperties;
import com.cobblemon.mod.common.battles.*;
import com.cobblemon.mod.common.battles.pokemon.BattlePokemon;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.cobblemon.mod.common.net.messages.client.battle.BattleMusicPacket;
import com.cobblemon.mod.common.pokemon.Pokemon;
import com.cobblemon.mod.common.util.PlayerExtensionsKt;
import dev.hyperspacewormholes.wormholes.Wormholes;
import java.util.*;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.apache.commons.lang3.ObjectUtils;
import org.jetbrains.annotations.Nullable;

// Everyone fights their own copy of the boss and they all share its HP
public final class Boss {
    public static final String TAG = "hyperspace_wormholes.boss";
    public static final String DATA_TAG = "hyperspace_wormholes_boss";
    private static final double PAIR_SPACING = 2;

    public enum Phase { FIGHT, CATCH }

    public interface Rules {
        Rules NONE = new Rules() {};

        default BattleAI getBattleAI(BattleAI defaultAI) {
            return defaultAI;
        }

        default boolean onDefeated(Boss boss) {
            return false;
        }

        default boolean isSaved() {
            return true;
        }

        default float getFleeDistance(float defaultDistance) {
            return defaultDistance;
        }

        default boolean onFormChange(Boss boss, BossDef.Form form) {
            return false;
        }

        default boolean canSkipForms() {
            return false;
        }

        default boolean hasUnevenSides() {
            return false;
        }

        default boolean hasReadyUp() {
            return false;
        }

        default boolean resetsBoosts() {
            return false;
        }

        default boolean showsAllies() {
            return false;
        }

        default int getTrainerSlots(ServerPlayer player) {
            return 1;
        }

        default boolean startsHidden() {
            return false;
        }
    }

    public record TrainerPokemon(PokemonEntity pokemon, @Nullable Pokemon target) {}

    final PokemonEntity entity;
    final String id;
    final String variantName;
    final ServerLevel level;
    final BossDef def;
    final double hpPerTrainer;
    final float yaw;
    final Rules rules;
    final List<BossTrainer> trainers = new ArrayList<>();
    final BossForms forms;
    final BossHealth health;
    final BossRounds rounds = new BossRounds(this);
    final BossMoves moves = new BossMoves(this);
    final BossGate gate = new BossGate(this);
    final BossBars hud = new BossBars(this);
    private final BossAllies allies = new BossAllies(this);
    final BossChat chat = new BossChat(this);
    private final BossFormScene formScene = new BossFormScene(this);
    private final Map<UUID, Vec3> sendOutSpots = new HashMap<>();
    private Vec3 home;
    private Phase phase = Phase.FIGHT;
    int hp;
    Map<String, Integer> statStages = Map.of();
    private int ticks;
    private int catchTicks;
    private boolean paused;
    private boolean hard;
    boolean ultimateUsed;
    private boolean ultimateUsedTwice;
    private @Nullable LegendWave wave;

    Boss(PokemonEntity entity, BossDef def, BossSave save, Rules rules) {
        this.entity = entity;
        this.id = entity.getUUID().toString();
        this.level = (ServerLevel) entity.level();
        this.def = def;
        this.variantName = save.variant();
        this.hpPerTrainer = save.hpPerTrainer();
        this.home = save.home();
        this.yaw = save.yaw();
        this.hard = save.hard();
        this.ultimateUsed = save.ultimateUsed();
        this.ultimateUsedTwice = save.ultimateUsedTwice();
        this.rules = rules;
        this.forms = new BossForms(this, variantName, save.form());
        this.health = new BossHealth(this, save.hpFraction());
        float formScale = forms.getCurrent().scale();
        if (formScale > 0) entity.getPokemon().setScaleModifier(formScale);
        Bosses.trackPokemon(entity.getPokemon(), this);
        health.showCurrent();
        save();
    }

    public PokemonEntity getEntity() {
        return entity;
    }

    public BossDef getDef() {
        return def;
    }

    public Phase getPhase() {
        return phase;
    }

    int getTicks() {
        return ticks;
    }

    boolean isPaused() {
        return paused;
    }

    public boolean isHard() {
        return hard;
    }

    @Nullable LegendWave getWave() {
        return wave;
    }

    public Component getName() {
        return entity.getPokemon().getSpecies().getTranslatedName();
    }

    String getNameText() {
        return getName().getString();
    }

    List<BossTrainer> getActiveTrainers() {
        return trainers.stream().filter(BossTrainer::isInBattle).toList();
    }

    public List<PokemonBattle> getBattles() {
        return getActiveTrainers().stream().map(t -> t.battle).toList();
    }

    public List<ServerPlayer> getPlayers() {
        return getActiveTrainers().stream().map(this::getPlayer).filter(Objects::nonNull).toList();
    }

    @Nullable ServerPlayer getPlayer(BossTrainer trainer) {
        return level.getServer().getPlayerList().getPlayer(trainer.player);
    }

    @Nullable BossTrainer findTrainer(@Nullable UUID player) {
        return getActiveTrainers().stream().filter(t -> t.player.equals(player)).findFirst().orElse(null);
    }

    public boolean isFighting(ServerPlayer player) {
        return findTrainer(player.getUUID()) != null;
    }

    @Nullable PokemonBattle findBattle(UUID player) {
        BossTrainer trainer = findTrainer(player);
        if (trainer == null) return null;
        return trainer.battle;
    }

    public @Nullable Entity getCurrentTarget() {
        List<BossTrainer> active = getActiveTrainers();
        if (phase != Phase.FIGHT || active.isEmpty()) return null;
        BossTrainer target = moves.findCurrentTarget();
        return (target == null ? active.getFirst() : target).getSentOutPokemon();
    }

    public List<TrainerPokemon> getTrainerPokemon() {
        List<TrainerPokemon> found = new ArrayList<>();
        for (BossTrainer trainer : getActiveTrainers()) {
            for (BattlePokemon pokemon : Bosses.getSentOut(trainer.playerActor)) {
                found.add(new TrainerPokemon(pokemon.getEntity(), findMoveTarget(trainer.battle, pokemon)));
            }
        }
        return found;
    }

    private static @Nullable Pokemon findMoveTarget(PokemonBattle battle, BattlePokemon user) {
        BattleMessage move = battle.getMajorBattleActions().get(user.getUuid());
        if (move == null) return null;
        BattlePokemon target = move.battlePokemon(2, battle);
        return target == null ? null : target.getEffectedPokemon();
    }

    public @Nullable Entity getAimedPokemon() {
        BossTrainer trainer = findTrainer(rounds.getAimedPlayer());
        if (trainer == null || phase != Phase.FIGHT || paused) return null;
        return trainer.getSentOutPokemon();
    }

    public void reserveSendOutSpot(UUID player, Vec3 pos) {
        sendOutSpots.put(player, pos);
    }

    @Nullable Vec3 getSendOutPos(ActiveBattlePokemon active) {
        for (BossTrainer trainer : trainers) {
            if (trainer.playerActor != active.getActor() || !sendOutSpots.containsKey(trainer.player)) continue;
            Vec3 pos = sendOutSpots.get(trainer.player);
            if (trainer.bossActor.trainerSlots < 2) return pos;

            Vec3 offset = pos.subtract(entity.position());
            boolean isFirst = trainer.playerActor.getActivePokemon().indexOf(active) < 1;
            double sideways = PAIR_SPACING + Math.max(0, getWidth(active) - 1) / 2;
            return pos.add(new Vec3(-offset.z, 0, offset.x).normalize().scale(isFirst ? -sideways : sideways));
        }
        return null;
    }

    private static double getWidth(ActiveBattlePokemon active) {
        if (active.getBattlePokemon() == null) return 1;
        Pokemon pokemon = active.getBattlePokemon().getEffectedPokemon();
        return pokemon.getForm().getHitbox().width() * pokemon.getForm().getBaseScale() * pokemon.getEffectiveScale();
    }

    void setWave(@Nullable LegendWave wave) {
        this.wave = wave;
        if (wave != null) gate.close();
        hud.resendHealth();
    }

    public static boolean sendPacket(@Nullable ServerPlayer player, CustomPacketPayload payload) {
        if (player == null || !ServerPlayNetworking.canSend(player, payload.type())) return false;
        ServerPlayNetworking.send(player, payload);
        return true;
    }

    public @Nullable BossCamera getCamera() {
        return forms.getCamera();
    }

    public void placeCamera(@Nullable BossCamera camera) {
        forms.placeCamera(camera);
    }

    public BattleStartResult joinBySendingOut(ServerPlayer player, UUID lead) {
        if (!rules.hasReadyUp() || isFighting(player)) return join(player, lead);
        if (trainers.isEmpty()) return refuseJoin(player, "ready_up_first", "Right-click %s when you're ready.", getName());
        return refuseJoin(player, "already_started", "The battle with %s has already started.", getName());
    }

    public BattleStartResult join(ServerPlayer player, @Nullable UUID lead) {
        if (!ShowdownPool.isAvailable() || phase != Phase.FIGHT || player.isSpectator() || !player.isAlive() || player.level() != level) {
            return new ErroredBattleStart();
        }
        if (isFighting(player) || BattleRegistry.getBattleByParticipatingPlayer(player) != null) {
            return refuseJoin(player, "in_battle", "You're already in a battle.");
        }
        if (!hasRoom(0)) return refuseFull(player);

        List<BattlePokemon> team = new ArrayList<>(PlayerExtensionsKt.party(player).toBattleTeam(false, false, lead));
        team.sort(Comparator.comparing(p -> p.getHealth() <= 0));
        int healthyCount = (int) team.stream().filter(p -> p.getHealth() > 0).count();
        if (healthyCount == 0) return refuseJoin(player, "no_pokemon", "You have no Pokémon able to battle.");

        BossTrainer trainer = BossTrainer.create(this, player, team, healthyCount);
        BossActor bossActor = trainer.bossActor;
        // Has to be added first, the battle needs the new max HP to start
        trainers.add(trainer);
        health.rescale();
        ShowdownPool.call("addMember", trainer.bossCopy.getUuid().toString(), id, bossActor.trainerSlots);

        BattleFormat format = BattleFormat.Companion.getGEN_9_SINGLES();
        if (bossActor.hasUnevenSides) format = BattleFormat.Companion.getGEN_9_DOUBLES();
        BattleSide playerSide = new BattleSide(trainer.playerActor);
        BattleStartResult result = BattleRegistry.startBattle(format, playerSide, new BattleSide(bossActor), true);
        if (!(result instanceof SuccessfulBattleStart started)) {
            trainers.remove(trainer);
            BossTrainer.forgetCopy(trainer.bossCopy);
            health.rescale();
            return result;
        }

        trainer.battle = started.getBattle();
        Bosses.trackBattle(trainer.battle, this);
        sendPacket(player, new BossBanPayload(def.bannedMoves));
        entity.setBattleId(null); // Cobblemon won't let anyone else start a battle with it while it has one
        String attached = ShowdownPool.call("attach", trainer.getBattleId());
        if (!attached.equals("1")) {
            Wormholes.LOGGER.warn("[boss] {}'s battle has {} Pokemon on the shared HP (expected 1)", trainer.name, attached);
        }
        Wormholes.LOGGER.debug("[boss] {} joined {} ({} trainers): {}/{} HP", trainer.name, getNameText(), trainers.size(),
                hp, health.maxHp);
        return result;
    }

    public boolean hasRoom(int waiting) {
        return trainers.size() + waiting < def.getMaxTrainers();
    }

    public BattleStartResult refuseFull(ServerPlayer player) {
        int cap = def.getMaxTrainers();
        if (cap == 1) return refuseJoin(player, "already_started", "The battle with %s has already started.", getName());
        return refuseJoin(player, "full", "%s already has %s trainers fighting it.", getName(), cap);
    }

    private static BattleStartResult refuseJoin(ServerPlayer player, String key, String fallback, Object... args) {
        player.sendSystemMessage(Component.translatableWithFallback("hyperspace_wormholes.boss." + key, fallback, args)
                .withStyle(ChatFormatting.RED));
        return new ErroredBattleStart();
    }

    private void cleanUp(BossTrainer trainer) {
        BossTrainer.forgetCopy(trainer.bossCopy);
        Bosses.untrackBattle(trainer.battle);
        sendPacket(getPlayer(trainer), new BossBanPayload(List.of()));
        hud.clear(trainer);
        allies.hideFrom(trainer);
    }

    private void reveal() {
        if (health.shownHp != hp) health.showCurrent();
    }

    void tick() {
        ticks++;
        health.readPool();
        removeFinishedTrainers();
        formScene.tick();
        try {
            rounds.tick();
        } catch (RuntimeException e) {
            Wormholes.LOGGER.error("[boss] {}'s round failed", getNameText(), e);
        }
        gate.tick();
        reveal();
        updateEntity();
        chat.tick();
        hud.tick();
        allies.tick();
        if (phase == Phase.CATCH) tickCatchPhase();
        else health.tickEmptyHeal();
    }

    private void tickCatchPhase() {
        catchTicks++;
        if (rules != Rules.NONE) return;
        if (trainers.isEmpty() || catchTicks > BossConfig.get().catchSeconds * 20) endCatchPhase();
    }

    private void removeFinishedTrainers() {
        for (BossTrainer t : getActiveTrainers()) {
            ServerPlayer player = getPlayer(t);
            boolean isHere = player != null && player.isAlive() && !player.isRemoved() && player.level() == level;
            if (!isHere) t.battle.stop();
        }
        List<BossTrainer> done = trainers.stream().filter(t -> t.battle != null && t.battle.getEnded()).toList();
        if (done.isEmpty()) return;
        trainers.removeAll(done);
        done.forEach(this::cleanUp);
        Wormholes.LOGGER.debug("[boss] {} left {} ({} trainers left)", done.stream().map(t -> t.name).toList(), getNameText(),
                trainers.size());
        if (trainers.isEmpty()) {
            if (rules.resetsBoosts()) resetBoosts();
            health.sync();
        } else {
            health.rescale();
        }
    }

    private void resetBoosts() {
        ShowdownPool.call("resetBoosts", id);
        statStages = Map.of();
        rounds.allowStartBoosts();
    }

    void changeForm(BossDef.Form next) {
        forms.change(next);
        save();
        ShowdownPool.call("cancel", id, true);
        Wormholes.LOGGER.debug("[boss] {} changes to form {} at {}/{} HP", getNameText(), forms.getIndex(), hp,
                health.maxHp);
        paused = rules.onFormChange(this, next);
        if (paused) return;
        applyForm(next);
        if (next.music() != null) getPlayers().forEach(player -> playMusic(player, next.music()));
        powerUp(next.boosts());
        paused = next.powerUpTicks() > 0;
        formScene.resumeIn(next.powerUpTicks());
    }

    public static void playMusic(ServerPlayer player, @Nullable ResourceLocation music) {
        new BattleMusicPacket(music, 1f, 1f, true).sendToPlayer(player);
    }

    public void setHard(boolean hard) {
        this.hard = hard;
        save();
    }

    public void refreshBaseHp() {
        health.recalculate(health.getFraction());
        health.sync();
    }

    public void waitForEveryone() {
        gate.close();
    }

    public void resume() {
        paused = false;
        gate.close();
        rounds.restartIdleTime();
    }

    public void startNextTurns() {
        resume();
        for (BossTrainer t : getActiveTrainers()) ShowdownPool.call("startNextTurn", t.getBattleId());
    }

    public void applyForm(BossDef.Form next) {
        forms.show(next);
        health.recalculate(health.getFraction());
        health.updatePool();
        String result = ShowdownPool.call("transform", id, next.species(), next.level(), next.ability(), next.item(), next.zItem(),
                String.join(",", next.moves()));
        moves.forgetUltimate();
        hud.resendHealth();
        health.sync();
        Bosses.sendCamera(this);
        formScene.start(next);
        Wormholes.LOGGER.debug("[boss] {} took form {}: {}/{} HP, Showdown has {}", getNameText(), forms.getShownIndex(),
                hp, health.maxHp, result);
    }

    void markUltimateUsed() {
        ultimateUsedTwice |= ultimateUsed;
        ultimateUsed = true;
        save();
    }

    boolean canUseUltimateAgain() {
        return hard && !ultimateUsedTwice;
    }

    public void powerUp(Map<String, Integer> boosts) {
        if (boosts.isEmpty()) return;
        List<String> changes = new ArrayList<>();
        boosts.forEach((name, by) -> {
            for (String stat : BossBoosts.findStats(name, entity.getPokemon().getForm(), hard)) changes.add(stat + ":" + by);
        });
        ShowdownPool.call("boost", id, String.join(",", changes));
        statStages = ShowdownPool.readState(id).getChangedStages();
        Component line = Component.translatableWithFallback("hyperspace_wormholes.boss.powering_up", "%s is powering up!", getName())
                .withStyle(ChatFormatting.GOLD);
        Bosses.sendOwnUpdate(() -> getActiveTrainers().forEach(t -> t.battle.broadcastChatMessage(line)));
        Wormholes.LOGGER.debug("[boss] {} powers up {}: stages {}", getNameText(), changes, statStages);
    }

    void defeat() {
        ShowdownPool.call("cancel", id, false);
        phase = Phase.CATCH;
        catchTicks = 0;
        Wormholes.LOGGER.debug("[boss] {} beaten at {}/{} with {} trainers", getNameText(), hp, health.maxHp, trainers.size());
        if (!rules.onDefeated(this)) {
            PokemonProperties.Companion.parse("uncatchable=false").apply(entity);
            if (def.defeatedProperties != null) PokemonProperties.Companion.parse(def.defeatedProperties).apply(entity);
        }
        save();
    }

    private void endCatchPhase() {
        for (PokemonBattle battle : getBattles()) battle.stop();
        entity.discard();
    }

    public void moveHome(Vec3 pos, float yaw) {
        home = pos;
        entity.moveTo(pos.x, pos.y, pos.z, yaw, 0f);
        entity.setYBodyRot(yaw);
        entity.setYHeadRot(yaw);
        entity.setDeltaMovement(Vec3.ZERO);
    }

    private void updateEntity() {
        if (entity.getPokemon().getCurrentHealth() != health.shownHp) entity.getPokemon().setCurrentHealth(health.shownHp);
        if (rules != Rules.NONE) return;
        entity.setBattleId(null);
        if (entity.isBusy()) return;
        if (entity.position().distanceToSqr(home) > 0.25) entity.moveTo(home.x, home.y, home.z, entity.getYRot(), 0f);
        entity.setDeltaMovement(Vec3.ZERO);
    }

    void save() {
        if (!rules.isSaved()) return;
        BossSave save = new BossSave(def.id, variantName, forms.getIndex(), ultimateUsed, ultimateUsedTwice, hard,
                hpPerTrainer, health.getFraction(), phase == Phase.CATCH, home, yaw);
        entity.getPokemon().getPersistentData().put(DATA_TAG, save.write());
    }

    void close() {
        for (BossTrainer trainer : trainers) {
            if (trainer.isInBattle()) trainer.battle.stop();
            cleanUp(trainer);
        }
        trainers.clear();
        health.dropPool();
        Bosses.forgetPokemon(entity.getPokemon());
    }

    public void endAllAsWins() {
        for (BossTrainer t : getActiveTrainers()) t.battle.writeShowdownAction(">forcewin " + t.playerActor.getShowdownId());
    }

    public void setHpFraction(double fraction) {
        if (wave != null) wave.setHpFraction(fraction);
        else health.setFraction(fraction);
    }

    String describe() {
        List<String> names = trainers.stream().map(t -> moves.wasAttackedLast(t) ? t.name + "*" : t.name).toList();
        int percent = (int) Math.ceil(hp * 100.0 / health.maxHp);
        String name = def.id.toString();
        if (!variantName.isEmpty()) name += " " + variantName;
        BossDef.Form form = forms.getCurrent();
        if (forms.getIndex() >= 0) name += ", form " + ObjectUtils.firstNonNull(form.name(), form.species());
        String state = phase.toString();
        if (paused) state += ", paused";
        if (ultimateUsed) state += ", ultimate used";
        return String.format("%s (%s) at %.0f %.0f %.0f: %s/%s HP (%s%%), stages %s, %s trainers %s, %s", getNameText(), name,
                home.x, home.y, home.z, hp, health.maxHp, percent, statStages, trainers.size(), names, state);
    }
}
