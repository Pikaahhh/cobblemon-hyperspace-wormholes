package dev.hyperspacewormholes.hyperspace;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import dev.hyperspacewormholes.wormholes.*;
import dev.hyperspacewormholes.wormholes.boss.*;
import dev.hyperspacewormholes.wormholes.network.BossTransitionPayload;
import dev.hyperspacewormholes.wormholes.ride.*;
import java.util.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

final class HoopaFight implements Boss.Rules {
    static final String ANIMATION_FOLDER = "hoopa_unbound_hyperspace/";
    private static final ResourceLocation BOSS_ID = Wormholes.id("hoopa_unbound");

    // Ticks until Hoopa turns up, the ones after ARRIVE_AT count from there
    private static final int NORMAL_TICKS = 200;
    private static final int GLITCH_TICKS = 60;
    private static final int BLANK_TICKS = 60;
    private static final int ARRIVE_AT = NORMAL_TICKS + GLITCH_TICKS + BLANK_TICKS;
    private static final int RING_AT = 12;
    private static final int RING_GROW_TICKS = 30;
    private static final int DESCEND_AT = RING_AT + RING_GROW_TICKS + 12;

    // Hoopa grabs the ring 70 ticks into the descend animation and it has to be back by then
    private static final int RING_CLOSE_AT = 70 - HoopaSkyRing.RETURN_TICKS - HoopaSkyRing.CLOSE_TICKS;
    private static final int REVEAL_AT = 4;
    private static final int DESCEND_TICKS = 80;

    private static final int RESEND_CLIP_EVERY = 400;
    private static final int JOIN_EVERY = 40;
    private static final int FAIL_TICKS = 200;
    private static final int WAIT_LIMIT = 20 * 120;
    private static final float TURN_STEP = 12;
    private static final float AIM_TURN_STEP = 6;

    private enum Stage { ARRIVE, DESCEND, WAITING, FIGHT, CALL, WAVE, CATCH, OPEN }

    private final int island;
    private final ServerLevel level;
    private final UUID startedBy;
    private final HoopaSpots spots;
    private final HoopaTrainers trainers;
    private final HoopaRewards rewards;

    private Stage stage = Stage.ARRIVE;
    private int ticks = -1;
    private int failTicks;
    private long joinAt = -1;
    private float landingYaw;
    private boolean returning;
    private boolean boostDue;
    private boolean spliced;
    private @Nullable PokemonEntity hoopa;
    // Comes with Hoopa, there's never one without the other until the portal opens
    private @Nullable HoopaSkyRing skyRing;
    private HoopaLegendCall call = HoopaLegendCall.CALLS.getFirst();
    private @Nullable HoopaLegends legends;

    HoopaFight(ServerPlayer startedBy, int island) {
        this.island = island;
        this.startedBy = startedBy.getUUID();
        level = startedBy.serverLevel();
        spots = new HoopaSpots(level, island);
        trainers = new HoopaTrainers(level, island);
        rewards = new HoopaRewards(spots, trainers);
        enter(startedBy);
    }

    void enter(ServerPlayer player) {
        trainers.enter(player.getUUID());
    }

    boolean isHoopa(Entity entity) {
        return hoopa == entity;
    }

    boolean isPortalOpen() {
        return stage == Stage.OPEN;
    }

    boolean isCountingDown() {
        return stage == Stage.ARRIVE && ticks < NORMAL_TICKS;
    }

    @Nullable Component getGlitchedClock(String time) {
        if (stage != Stage.ARRIVE || ticks >= NORMAL_TICKS + GLITCH_TICKS) return null;
        return HoopaEvent.scrambleText(time, Math.max(0, (ticks - NORMAL_TICKS) * time.length() / GLITCH_TICKS));
    }

    void markReady(ServerPlayer player) {
        if (stage == Stage.WAITING) trainers.markReady(player);
    }

    boolean spliceOut(ServerPlayer player) {
        if (stage == Stage.CATCH || stage == Stage.OPEN) return false;
        spliced = true;
        Hyperspace.LOGGER.debug("[hoopa] island {}: {} spliced out", island, player.getName().getString());
        openPortal();
        return true;
    }

    void tick() {
        ticks++;
        rewards.tickBottles(ticks);
        if (hoopa != null) {
            if (hoopa.isRemoved()) {
                fail("Hoopa Unbound is gone.");
                return;
            }
            // Clients forget a clip after a minute, and anyone who just got here never had it
            if (skyRing.isHoopaHidden() && ticks % RESEND_CLIP_EVERY == 0) skyRing.hideHoopa();
        }
        switch (stage) {
            case ARRIVE -> tickArrival();
            case DESCEND -> tickDescent();
            case WAITING -> tickWaiting();
            case FIGHT -> tickFight();
            case CALL, WAVE -> tickLegends();
            case CATCH -> tickCatching();
            case OPEN -> {
                if (spliced) PortalPull.tick(level, Zones.get(island), trainers.getPresent(), ticks);
            }
        }
    }

    static BossDef getBossDef() {
        return BossArena.getDef(BOSS_ID);
    }

    private void setStage(Stage next) {
        stage = next;
        ticks = 0;
        Hyperspace.LOGGER.debug("[hoopa] island {}: {}", island, stage);
    }

    private void tickArrival() {
        int sinceArrival = ticks - ARRIVE_AT;
        for (ServerPlayer player : trainers.getPresent()) {
            if (ticks == NORMAL_TICKS) PacketDistributor.sendToPlayer(player, new HoopaEvent.GlitchPacket(GLITCH_TICKS));
            if (ticks == NORMAL_TICKS + GLITCH_TICKS) player.displayClientMessage(Component.empty(), true);
            if (sinceArrival != 0) continue;
            spots.playSound(player.position(), SoundEvents.PORTAL_TRIGGER, 0.8f, 0.5f);
            spots.playSound(player.position(), SoundEvents.BEACON_DEACTIVATE, 1f, 0.6f);
        }

        switch (sinceArrival) {
            case 0 -> {
                if (!spawnHoopa()) fail("Hoopa Unbound couldn't spawn.");
            }
            case RING_AT -> skyRing.open();
            case RING_AT + 1 -> skyRing.grow(RING_GROW_TICKS);
            case RING_AT + RING_GROW_TICKS -> skyRing.fill();
            case DESCEND_AT -> startDescent();
            case DESCEND_AT + 1 -> setStage(Stage.DESCEND);
            default -> {}
        }
    }

    private boolean spawnHoopa() {
        BossDef def = getBossDef();
        float scale = def.scale > 0 ? def.scale : 1;
        PokemonEntity spawned = Bosses.spawn(level, def, null, spots.hoopaPos, spots.yaw, def.getHpPerTrainer(), scale, this);
        if (spawned == null) return false;

        spawned.addTag(WormholeDestinations.STAYS_PUT);
        hoopa = Scenes.trackEntity(spawned, HoopaEvent.TAG);
        skyRing = new HoopaSkyRing(spots, hoopa);
        skyRing.hideHoopa();

        MinecraftServer server = level.getServer();
        ServerPlayer starter = server.getPlayerList().getPlayer(startedBy);
        boolean beatenBefore = starter != null && starter.getExistingData(Wormholes.HOOPA_BEATEN).orElse(false);
        if (beatenBefore || server.getGameRules().getBoolean(Wormholes.ENABLE_HARD_BOSS_MODE)) {
            Bosses.startHardMode(Bosses.get(hoopa));
        }
        return true;
    }

    private void startDescent() {
        Vec3 pos = spots.hoopaPos;
        landingYaw = HoopaFeed.getYawTo(pos, returning ? spots.arrivalPos : getNearestPlayerPos());
        hoopa.moveTo(pos.x, pos.y, pos.z, landingYaw, 0f);
        HoopaBody.setYaw(hoopa, landingYaw);
        skyRing.clipHoopa(true);
        HoopaFeed.sendAnimation(hoopa, HoopaFeed.Action.PLAY, ANIMATION_FOLDER + "descend", landingYaw);
        skyRing.playSound(SoundEvents.PORTAL_TRAVEL, 0.6f, 1.6f);
    }

    private Vec3 getNearestPlayerPos() {
        return trainers.getNearestPos(hoopa.position(), spots.arrivalPos);
    }

    private void tickDescent() {
        HoopaBody.setYaw(hoopa, landingYaw);
        if (ticks == REVEAL_AT) hoopa.setInvisible(false);
        if (ticks == RING_CLOSE_AT) skyRing.flyToHoopa();
        if (ticks == DESCEND_TICKS) land();
    }

    private void land() {
        skyRing.clipHoopa(false);
        hoopa.setNoGravity(false);
        level.sendParticles(ParticleTypes.END_ROD, hoopa.getX(), hoopa.getY() + 0.5, hoopa.getZ(), 30, 2, 0.3, 2, 0.08);
        spots.playSound(hoopa.position(), SoundEvents.AMETHYST_BLOCK_CHIME, 2f, 0.7f);
        failTicks = 0;
        if (returning) {
            Boss boss = Bosses.get(hoopa);
            if (boss != null) boss.startNextTurns();
            returning = false;
            boostDue = true;
            setStage(Stage.FIGHT);
            return;
        }
        hoopa.cry();
        trainers.sendMessage(Component.literal("Hoopa is waiting for you. Right-click it when you're ready."));
        setStage(Stage.WAITING);
    }

    private void tickWaiting() {
        if (!trainers.getPresent().isEmpty()) HoopaBody.turnTowards(hoopa, getNearestPlayerPos(), TURN_STEP);
        List<ServerPlayer> able = trainers.getAble();
        boolean allReady = trainers.areAllReady(able);
        failIfStuck(able.isEmpty(), WAIT_LIMIT);
        if (allReady) startOpening();
    }

    private void startOpening() {
        trainers.takeSeats();
        BossDef def = getBossDef();
        BossTransitionPayload transition = BossArena.createOpening(def, 1);
        for (ServerPlayer player : trainers.getPresent()) {
            if (def.music != null) Boss.playMusic(player, def.music);
            PacketDistributor.sendToPlayer(player, transition);
        }

        joinAt = level.getGameTime() + transition.getBlackTick();
        setStage(Stage.FIGHT);
    }

    private void tickFight() {
        Boss boss = findBoss();
        if (boss == null) return;
        if (joinAt >= 0 && level.getGameTime() >= joinAt) {
            joinAt = -1;
            HoopaBody.setYaw(hoopa, spots.yaw);
            trainers.teleportToSeats(spots, boss);
            trainers.joinBattle(boss);
        } else if (joinAt < 0 && ticks % JOIN_EVERY == 0) {
            trainers.joinBattle(boss);
        }

        if (boss.getPhase() == Boss.Phase.CATCH) {
            rewards.start(boss);
            setStage(Stage.CATCH);
            return;
        }

        if (boostDue && hasEveryBattleStarted(boss)) {
            boostDue = false;
            boss.powerUp(Map.of("second_lowest", 1));
        }

        turnHoopa(boss);
        faceOpponents(boss);
        failIfStuck(joinAt < 0 && isNobodyFighting(boss), FAIL_TICKS);
    }

    private @Nullable Boss findBoss() {
        Boss boss = Bosses.get(hoopa);
        if (boss == null) fail("Hoopa Unbound isn't a boss anymore.");
        return boss;
    }

    private static boolean hasEveryBattleStarted(Boss boss) {
        return !boss.getBattles().isEmpty() && boss.getBattles().stream().allMatch(battle -> battle.getTurn() >= 1);
    }

    private void turnHoopa(Boss boss) {
        boolean stillOpening = joinAt >= 0;
        if (stillOpening && !trainers.getPresent().isEmpty()) {
            HoopaBody.turnTowards(hoopa, getNearestPlayerPos(), TURN_STEP);
            return;
        }
        Entity target = boss.getAimedPokemon();
        HoopaBody.turnTowards(hoopa, target != null ? target.position() : spots.arrivalPos, AIM_TURN_STEP);
    }

    private void faceOpponents(Boss boss) {
        List<PokemonEntity> fighters = new ArrayList<>();
        for (Boss.TrainerPokemon facing : boss.getTrainerPokemon()) {
            PokemonEntity pokemon = facing.pokemon();
            PokemonEntity opponent = legends == null ? hoopa : legends.getOpponent(facing);
            fighters.add(pokemon);
            HoopaBody.turnTowards(pokemon, opponent.position(), TURN_STEP);
            pokemon.getLookControl().setLookAt(opponent);
        }
        if (legends != null && !fighters.isEmpty()) legends.turnTowardsClosest(fighters, TURN_STEP);
    }

    private boolean isNobodyFighting(Boss boss) {
        return boss.getBattles().isEmpty() && trainers.getAble().isEmpty();
    }

    private void failIfStuck(boolean stuck, int limit) {
        failTicks = stuck ? failTicks + 1 : 0;
        if (failTicks >= limit) fail("Nobody left can battle.");
    }

    private void tickLegends() {
        Boss boss = findBoss();
        if (boss == null) return;
        if (legends == null) {
            legends = new HoopaLegends(spots, skyRing, hoopa, call);
            legends.summonAll();
        }
        legends.tickHoopa();
        if (stage == Stage.CALL) startWaveOnceReady(boss);
        else tickWave(boss);
    }

    private void startWaveOnceReady(Boss boss) {
        if (!legends.areReady()) return;
        if (legends.isEmpty()) {
            bringHoopaBack();
            return;
        }
        legends.startWave(boss);
        setStage(Stage.WAVE);
    }

    private void tickWave(Boss boss) {
        legends.tickWave();
        faceOpponents(boss);
        if (legends.isWaveCleared()) {
            legends.finishWave();
            if (legends.isEmpty()) bringHoopaBack();
            return;
        }
        if (ticks % JOIN_EVERY == 0) trainers.joinBattle(boss);
        failIfStuck(isNobodyFighting(boss), FAIL_TICKS);
    }

    private void bringHoopaBack() {
        returning = true;
        legends = null;
        startDescent();
        setStage(Stage.DESCEND);
    }

    private void tickCatching() {
        if (rewards.tickUntilCaught(hoopa, skyRing, ticks)) openPortal();
    }

    private void fail(String reason) {
        Hyperspace.LOGGER.debug("[hoopa] island {}: the event fails ({})", island, reason);
        openPortal();
    }

    private void openPortal() {
        if (legends != null) legends.callOff();
        legends = null;
        rewards.removePrizes();
        if (skyRing != null) skyRing.close();
        if (hoopa != null) {
            releaseHoopa();
            HoopaLegends.vanish(spots, hoopa);
            hoopa = null;
        }
        setStage(Stage.OPEN);
    }

    void remove() {
        if (legends != null) legends.remove();
        rewards.removePrizes();
        if (hoopa != null) releaseHoopa();
        Scenes.remove(hoopa);
        if (skyRing != null) skyRing.remove();
        rewards.removeBottles();
    }

    private void releaseHoopa() {
        PrizeOwners.remove(hoopa);
        Bosses.release(hoopa);
    }

    @Override
    public boolean onDefeated(Boss boss) {
        HoopaRewards.saveWin(boss);
        boss.endAllAsWins();
        return true;
    }

    @Override
    public boolean onFormChange(Boss boss, BossDef.Form form) {
        int index = getBossDef().forms.indexOf(form);
        if (stage != Stage.FIGHT || index < 0 || index >= HoopaLegendCall.CALLS.size()) return false;
        call = HoopaLegendCall.CALLS.get(index);
        setStage(Stage.CALL);
        return true;
    }

    @Override
    public int getTrainerSlots(ServerPlayer player) {
        return trainers.cameAlone(player) ? 2 : 1;
    }

    @Override
    public float getFleeDistance(float usual) {
        return -1;
    }

    @Override
    public boolean isSaved() {
        return false;
    }

    @Override
    public boolean canSkipForms() {
        return true;
    }

    @Override
    public boolean hasUnevenSides() {
        return true;
    }

    @Override
    public boolean startsHidden() {
        return true;
    }
}
