package dev.hyperspacewormholes.wormholes.ride;

import com.cobblemon.mod.common.api.Priority;
import com.cobblemon.mod.common.api.events.CobblemonEvents;
import com.cobblemon.mod.common.api.pokemon.PokemonProperties;
import com.cobblemon.mod.common.battles.SuccessfulBattleStart;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.cobblemon.mod.common.pokemon.Pokemon;
import dev.hyperspacewormholes.wormholes.*;
import dev.hyperspacewormholes.wormholes.boss.*;
import dev.hyperspacewormholes.wormholes.modes.Progression;
import dev.hyperspacewormholes.wormholes.network.*;
import dev.hyperspacewormholes.wormholes.world.Zone;
import java.util.*;
import kotlin.Unit;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.util.Mth;
import net.minecraft.world.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.apache.commons.lang3.ObjectUtils;
import org.jetbrains.annotations.Nullable;

public final class NecrozmaFight implements Boss.Rules {
    public static final int ULTRA_BURST_TICKS = 466;
    public static final int ULTRA_FORM_TICKS = 223;
    private static final String BOSS_TAG = "hyperspace_wormholes.necrozma_boss";
    private static final ResourceLocation BOSS_ID = Wormholes.id("necrozma_megalopolis");
    private static final int RETRY_TICKS = 200;
    private static final int START_GRACE_TICKS = 200;
    private static final int EMPTY_TICKS = 100;
    private static final int DEFAULT_HOLD_TICKS = 30;
    private static final double LOOK_RANGE = 48;
    private static final float MAX_IDLE_TURN = 8;
    private static final float MAX_BATTLE_TURN = 15;

    // Ticks into the Ultra Burst, everyone gets moved while the screen's black
    private static final BossTransitionPayload FADE_OUT = new BossTransitionPayload(true, 0, 24, 12, 24, 0);
    private static final BossTransitionPayload FADE_BACK = new BossTransitionPayload(false, 0, 12, 20, 12, 0);
    private static final int PLACE_AT = FADE_OUT.getBlackTick();
    private static final int BURST_AT = PLACE_AT + FADE_OUT.hold();
    private static final int NEW_FORM_AT = BURST_AT + ULTRA_FORM_TICKS;
    private static final int FADE_BACK_AT = BURST_AT + ULTRA_BURST_TICKS;
    private static final int PLACE_BACK_AT = FADE_BACK_AT + FADE_BACK.getBlackTick();
    private static final int POWER_UP_AT = FADE_BACK_AT + FADE_BACK.getLength();

    private enum Stage { WAITING, OPENING, BATTLE, BURST, DEFEAT, CATCH }

    private static final List<NecrozmaFight> FIGHTS = new ArrayList<>();
    private static @Nullable Entity spawning;

    private final ServerLevel level;
    private final Vec3 centre;
    private final Vec3 arrival;
    private final boolean shiny;
    private final String variant;
    private final NecrozmaSpots spots;
    private final NecrozmaTrainers trainers;
    private final NecrozmaPrizes prizes;
    private final HiddenPokemon hiddenPokemon = new HiddenPokemon();
    private Stage stage = Stage.WAITING;
    private int stageTicks;
    private int age;
    private int emptyTicks;
    private long retryAt;
    private @Nullable PokemonEntity boss;
    private BossDef.Form form;
    private BossTransitionPayload opening;
    private NecrozmaDefeat defeat;

    private NecrozmaFight(ServerLevel level, Vec3 centre, Vec3 arrival, boolean shiny) {
        this.level = level;
        this.centre = centre;
        this.arrival = arrival;
        this.shiny = shiny;
        this.variant = level.getRandom().nextBoolean() ? "dusk" : "dawn";
        this.spots = new NecrozmaSpots(level, centre);
        this.trainers = new NecrozmaTrainers(level, centre, getBossDef());
        this.prizes = new NecrozmaPrizes(level, spots.getStairsYaw());
        this.boss = spawnBoss(arrival);
    }

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(server -> FIGHTS.removeIf(NecrozmaFight::tickUntilOver));
        ServerEntityEvents.ENTITY_LOAD.register(NecrozmaFight::onLoad);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> FIGHTS.clear());
        UseEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
            if (!(player instanceof ServerPlayer clicker)) return InteractionResult.PASS;
            for (NecrozmaFight fight : FIGHTS) {
                if (fight.boss != entity) continue;
                // One right-click gets here twice, and only the first has a hit
                if (hand == InteractionHand.MAIN_HAND && hit != null) fight.markReady(clicker);
                return InteractionResult.SUCCESS;
            }
            return InteractionResult.PASS;
        });
        BossArena.blockSendOuts(player ->
                FIGHTS.stream().anyMatch(fight -> fight.stage == Stage.OPENING && fight.trainers.isFighting(player)));
        PrizeOwners.register();
        CobblemonEvents.THROWN_POKEBALL_HIT.subscribe(Priority.HIGHEST, event -> {
            if (!event.getPokemon().getTags().contains(BOSS_TAG)) return Unit.INSTANCE;
            event.cancel();
            if (event.getPokeBall().getOwner() instanceof ServerPlayer thrower) {
                thrower.sendSystemMessage(Component.translatable("hyperspace_wormholes.necrozma.ball_knocked")
                        .withStyle(ChatFormatting.RED));
            }
            return Unit.INSTANCE;
        });
    }

    static void startFight(ServerLevel level, Zone zone, Vec3 arrival, @Nullable String properties) {
        if (zone.spot() == null) return;
        Vec3 centre = zone.getStandingPos(zone.spot());
        if (FIGHTS.stream().anyMatch(fight -> fight.level == level && fight.centre.distanceToSqr(centre) < 1)) return;
        NecrozmaFight fight = new NecrozmaFight(level, centre, arrival, properties != null && properties.contains("shiny=true"));
        if (fight.boss == null) return;
        FIGHTS.add(fight);
        Wormholes.LOGGER.debug("[necrozma] {} Necrozma waits at {}", fight.variant, centre);
    }

    public static boolean isBoss(Entity entity) {
        return !entity.level().isClientSide() && entity.getTags().contains(BOSS_TAG);
    }

    public static boolean cannotFaint(Pokemon pokemon) {
        PokemonEntity entity = pokemon.getEntity();
        return entity != null && !entity.isRemoved() && pokemon.isWild() && isBoss(entity);
    }

    public static boolean isInCutscene(ServerPlayer player) {
        return FIGHTS.stream().anyMatch(fight -> fight.trainers.isFighting(player)
                && (fight.stage == Stage.OPENING || fight.stage == Stage.BURST || fight.stage == Stage.DEFEAT));
    }

    private static void onLoad(Entity entity, ServerLevel level) {
        if (entity == spawning || !(entity instanceof PokemonEntity)) return;
        boolean leftoverPrize = NecrozmaPrizes.isLeftover(entity);
        boolean leftoverBoss = entity.getTags().contains(BOSS_TAG) && FIGHTS.stream().noneMatch(fight -> fight.boss == entity);
        if (leftoverPrize || leftoverBoss) entity.discard();
    }

    private static BossDef getBossDef() {
        return BossArena.getDef(BOSS_ID);
    }

    private boolean tickUntilOver() {
        age++;
        emptyTicks++;
        if (!level.players().stream().allMatch(ServerPlayer::isSpectator)) emptyTicks = 0;
        if (age <= START_GRACE_TICKS || emptyTicks <= EMPTY_TICKS) return tickStage();

        hiddenPokemon.showAll();
        prizes.remove();
        removeBoss();
        return true;
    }

    private boolean tickStage() {
        stageTicks++;
        switch (stage) {
            case WAITING -> {
                if (boss == null || boss.isRemoved()) boss = spawnBoss(getIdleLookPos());
                if (boss == null) return true;
                turnTowards(getIdleLookPos(), MAX_IDLE_TURN);
                if (trainers.areAllReady()) startOpening();
            }
            case OPENING -> {
                if (stageTicks < opening.getBlackTick()) return false;
                placeFighters();
                startBattle();
            }
            case BATTLE -> tickBattle();
            case BURST -> tickBurst();
            case DEFEAT -> {
                if (boss.isRemoved()) return true;
                tickDefeat();
            }
            case CATCH -> {
                prizes.tick();
                return prizes.isEmpty();
            }
        }
        return false;
    }

    private @Nullable PokemonEntity spawnBoss(Vec3 lookAt) {
        BossDef def = getBossDef();
        String properties = String.join(" ", "species=cobblemon:necrozma", def.properties,
                def.getVariant(variant).properties(), "uncatchable shiny=" + shiny);
        try {
            PokemonEntity entity = PokemonProperties.Companion.parse(properties).createEntity(level);
            if (def.scale > 0) entity.getPokemon().setScaleModifier(def.scale);
            WildsShadows.place(entity, centre, WildsShadows.getYawTo(centre, lookAt));
            prepareEntity(level, entity, BOSS_TAG);
            addToLevel(entity);
            return entity;
        } catch (RuntimeException e) {
            Wormholes.LOGGER.error("Couldn't spawn the Megalopolis Necrozma '{}'", properties, e);
            return null;
        }
    }

    static void prepareEntity(ServerLevel level, PokemonEntity entity, String tag) {
        entity.setNoAi(true);
        entity.setInvulnerable(true);
        entity.addTag(tag);
        entity.addTag(WormholeDestinations.STAYS_PUT);
        UltraStays.keep(level, entity);
        entity.getEntityData().set(PokemonEntity.getUNBATTLEABLE(), true);
    }

    private void addToLevel(PokemonEntity entity) {
        spawning = entity;
        try {
            level.addFreshEntity(entity);
        } finally {
            spawning = null;
        }
    }

    private Vec3 getIdleLookPos() {
        Vec3 closest = arrival;
        double closestDistance = Double.MAX_VALUE;
        for (ServerPlayer player : level.players()) {
            double distance = player.position().subtract(centre).horizontalDistanceSqr();
            if (player.isSpectator() || !player.isAlive() || distance > LOOK_RANGE * LOOK_RANGE) continue;
            if (distance >= closestDistance) continue;
            closest = player.position();
            closestDistance = distance;
        }
        return closest;
    }

    private void turnTowards(Vec3 pos, float maxTurn) {
        float targetYaw = WildsShadows.getYawTo(boss.position(), pos);
        float yawLeft = Mth.wrapDegrees(targetYaw - boss.getYRot());
        float bodyLeft = Mth.wrapDegrees(targetYaw - boss.yBodyRot);
        if (Math.abs(yawLeft) < 0.01f && Math.abs(bodyLeft) < 0.01f) return;
        StaticPokemon.setYaw(boss, boss.getYRot() + Mth.clamp(yawLeft, -maxTurn, maxTurn));
    }

    private void markReady(ServerPlayer player) {
        if (stage != Stage.WAITING || level.getGameTime() < retryAt) return;
        trainers.markReady(player);
    }

    private void startOpening() {
        trainers.startFighting();
        BossArena.recallPokemon(trainers.getPresent());

        BossDef def = getBossDef();
        opening = BossArena.createOpening(def, DEFAULT_HOLD_TICKS);
        trainers.playMusic(ObjectUtils.firstNonNull(def.getVariant(variant).music(), def.music));
        trainers.sendPacket(opening);
        setStage(Stage.OPENING);
    }

    private void placeFighters() {
        Vec3 bossPos = spots.findBossPos();
        boss.setNoGravity(false);
        WildsShadows.place(boss, bossPos, spots.getBossYaw(bossPos));
        trainers.findSeats(spots).forEach((player, seat) -> {
            teleport(player, seat.trainerPos(), bossPos);
            for (PokemonEntity pokemon : Bosses.getSentOut(player)) {
                Vec3 pokemonPos = spots.findGround(seat.pokemonPos());
                pokemon.getNavigation().stop();
                WildsShadows.place(pokemon, pokemonPos, WildsShadows.getYawTo(pokemonPos, bossPos));
            }
        });
    }

    private void teleport(ServerPlayer player, Vec3 pos, Vec3 lookAt) {
        player.teleportTo(level, pos.x, pos.y, pos.z, Set.of(), WildsShadows.getYawTo(pos, lookAt), 0f);
    }

    private void startBattle() {
        List<ServerPlayer> players = trainers.getPresent();
        if (boss.isRemoved() || players.isEmpty()) {
            trainers.clear();
            setStage(Stage.WAITING);
            return;
        }

        trainers.setChallenger(players.getFirst());
        Boss bossFight = Bosses.makeBoss(boss, getBossDef(), variant, this);
        Bosses.checkHardMode(bossFight, players.getFirst(), Wormholes.NECROZMA_BEATEN);
        boss.setNoGravity(false);

        boolean joined = false;
        for (Map.Entry<ServerPlayer, NecrozmaSpots.Seat> each : trainers.findSeats(spots).entrySet()) {
            ServerPlayer player = each.getKey();
            bossFight.reserveSendOutSpot(player.getUUID(), each.getValue().pokemonPos());
            if (bossFight.join(player, null) instanceof SuccessfulBattleStart) joined = true;
        }
        if (joined) {
            bossFight.waitForEveryone();
            setStage(Stage.BATTLE);
            return;
        }

        Bosses.release(boss);
        for (ServerPlayer player : players) Boss.playMusic(player, null);
        waitForRetry();
    }

    private void tickBattle() {
        Boss bossFight = Bosses.get(boss);
        if (bossFight == null) {
            resetAfterLoss();
            return;
        }
        if (!boss.isRemoved() && !boss.isBusy() && bossFight.getPhase() == Boss.Phase.FIGHT) {
            Entity target = bossFight.getAimedPokemon();
            Vec3 lookAt = target != null ? target.position() : boss.position().add(NecrozmaSpots.STAIRS);
            turnTowards(lookAt, MAX_BATTLE_TURN);
        }
        if (!bossFight.getBattles().isEmpty()) return;

        if (bossFight.getPhase() != Boss.Phase.CATCH) {
            resetAfterLoss();
            return;
        }
        defeat = new NecrozmaDefeat(boss);
        setStage(Stage.DEFEAT);
        BossArena.recallPokemon(trainers.getPresent());
        placeForCutscene();
        int sceneTicks = getBossDef().defeatTicks;
        trainers.sendToNearby(new NecrozmaScenePayload(NecrozmaScenePayload.DEFEAT, boss.getId(), sceneTicks,
                spots.findGround(centre), spots.getStairsYaw()));
    }

    private void resetAfterLoss() {
        hiddenPokemon.showAll();
        removeBoss();
        boss = spawnBoss(trainers.getChallengerPos(getIdleLookPos()));
        waitForRetry();
    }

    private void waitForRetry() {
        retryAt = level.getGameTime() + RETRY_TICKS;
        trainers.clear();
        setStage(Stage.WAITING);
    }

    private void removeBoss() {
        if (boss == null) return;
        Bosses.release(boss);
        if (!boss.isRemoved()) boss.discard();
    }

    private void setStage(Stage next) {
        stage = next;
        stageTicks = 0;
        // Cobblemon ignores send outs at an unbattleable Pokemon, so you'd never get told that the battle already started
        boolean isFighting = stage == Stage.BATTLE || stage == Stage.BURST;
        if (boss != null) boss.getEntityData().set(PokemonEntity.getUNBATTLEABLE(), !isFighting);
        Wormholes.LOGGER.debug("[necrozma] {} Necrozma: {} with {} trainers", variant, stage, trainers.count());
    }

    private void tickBurst() {
        Boss bossFight = Bosses.get(boss);
        if (bossFight == null || bossFight.getBattles().isEmpty()) {
            resetAfterLoss();
            return;
        }
        int tick = stageTicks - 1;
        int powerUpTicks = getBossDef().getPowerUpTicks(form);
        if (tick == 0) {
            trainers.stopMusic();
            trainers.sendPacket(FADE_OUT.withHiddenUi(FADE_BACK_AT - FADE_OUT.getLength() + 2));
        } else if (tick == PLACE_AT) {
            placeForCutscene();
        } else if (tick == BURST_AT) {
            trainers.sendToNearby(new UltraBurstPayload(boss.getId(), ULTRA_BURST_TICKS));
        } else if (tick == NEW_FORM_AT) {
            bossFight.applyForm(form);
        } else if (tick == FADE_BACK_AT) {
            trainers.sendPacket(FADE_BACK.withHiddenUi(powerUpTicks));
        } else if (tick == PLACE_BACK_AT) {
            hiddenPokemon.showAll();
            placeFighters();
        } else if (tick == POWER_UP_AT) {
            trainers.playMusic(form.music());
            bossFight.powerUp(form.boosts());
            trainers.sendToNearby(new NecrozmaScenePayload(NecrozmaScenePayload.POWER_UP, boss.getId(), powerUpTicks));
        } else if (tick >= POWER_UP_AT + powerUpTicks) {
            bossFight.resume();
            setStage(Stage.BATTLE);
        }
    }

    private void placeForCutscene() {
        boss.setNoGravity(false);
        WildsShadows.place(boss, spots.findGround(centre), spots.getStairsYaw());
        List<ServerPlayer> players = trainers.getPresent();
        for (int i = 0; i < players.size(); i++) {
            teleport(players.get(i), spots.findCutscenePos(i, players.size()), centre);
            Bosses.getSentOut(players.get(i)).forEach(hiddenPokemon::hide);
        }
    }

    private void tickDefeat() {
        BossDef def = getBossDef();
        defeat.tick(def, stageTicks);
        if (stageTicks < def.defeatTicks) return;

        defeat.finish();
        hiddenPokemon.showAll();
        if (GameplayConfig.get().bossCatches) prizes.spawn(boss, trainers.getPresent());
        removeBoss();
        boss = null;
        setStage(Stage.CATCH);
    }

    @Override
    public boolean isSaved() {
        return false;
    }

    @Override
    public float getFleeDistance(float usual) {
        return -1;
    }

    @Override
    public boolean onDefeated(Boss boss) {
        boss.endAllAsWins();
        for (ServerPlayer player : trainers.getPresent()) {
            player.setAttached(Wormholes.NECROZMA_BEATEN, true);
            Progression.necrozmaDefeated(player);
            WormholesAdvancements.onUltraNecrozmaBeaten(player);
        }
        return true;
    }

    @Override
    public boolean showsAllies() {
        return true;
    }

    @Override
    public boolean hasReadyUp() {
        return true;
    }

    @Override
    public boolean onFormChange(Boss boss, BossDef.Form next) {
        if (stage != Stage.BATTLE) return false;
        form = next;
        setStage(Stage.BURST);
        return true;
    }
}
