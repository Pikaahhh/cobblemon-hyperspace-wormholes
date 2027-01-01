package dev.hyperspacewormholes.wormholes.zmove;

import com.cobblemon.mod.common.api.battles.model.PokemonBattle;
import com.cobblemon.mod.common.api.battles.model.actor.*;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import dev.hyperspacewormholes.usum.MoveFx;
import dev.hyperspacewormholes.wormholes.Wormholes;
import dev.hyperspacewormholes.wormholes.network.*;
import dev.hyperspacewormholes.wormholes.ride.OwnEncounters;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import kotlin.Unit;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import static dev.hyperspacewormholes.wormholes.zmove.BurnsSkyTimeline.*;

final class BurnsSkyMove {
    private static final int RETREAT_CHECKS = 16;
    private static final double VIEW_RANGE = 192;
    private static final double FLEE_MARGIN = 4;
    private static final float SOUND_RANGE = 120;

    private static final List<Retreat> RETREATS = List.of(new Retreat(1, 1), new Retreat(0.75, 1), new Retreat(0.5, 1),
            new Retreat(0.25, 1), new Retreat(0, 1), new Retreat(0.75, 0.75), new Retreat(0.5, 0.5), new Retreat(0.25, 0.25));

    private record Retreat(double back, double up) {}

    final PokemonEntity user;
    private final ServerLevel level;
    private final int targetId;
    private final Vec3 targetCentre;
    private final Vec3 targetFeet;
    private final Vec3 dir;
    private final Vec3 startPos;
    private final List<ServerPlayer> viewers;
    final CompletableFuture<Unit> future = new CompletableFuture<>();
    private final boolean hadNoGravity;
    private double back;
    private double rise;
    private Vec3 lastPos;
    private Vec3 releasePos;
    private boolean moving;
    int age;
    private @Nullable BlockPos lightPos;
    private BlockState replacedBlock;

    BurnsSkyMove(PokemonEntity user, ServerLevel level, List<Entity> targets) {
        this.user = user;
        this.level = level;
        targetId = targets.getFirst().getId();
        targetFeet = MoveFx.getCentre(targets);
        Vec3 centres = Vec3.ZERO;
        for (Entity target : targets) centres = centres.add(target.getBoundingBox().getCenter());
        targetCentre = centres.scale(1.0 / targets.size());
        startPos = user.position();
        lastPos = startPos;
        Vec3 ahead = targetFeet.subtract(startPos).multiply(1, 0, 1);
        dir = ahead.lengthSqr() < 1e-4 ? Vec3.directionFromRotation(0, user.getYRot()) : ahead.normalize();
        viewers = level.getPlayers(player -> player.distanceToSqr(user) < VIEW_RANGE * VIEW_RANGE
                && targets.stream().allMatch(target -> target.broadcastToPlayer(player)));
        hadNoGravity = user.isNoGravity();
        age = -LightThatBurnsTheSky.getZPowerTicksLeft(user);
    }

    void startRetreat(List<PokemonBattle> battles) {
        List<Entity> trainers = new ArrayList<>();
        double maxDistance = Double.MAX_VALUE;
        for (PokemonBattle battle : battles) {
            for (BattleActor actor : battle.getActors()) {
                if (actor instanceof FleeableBattleActor wild && wild.getFleeDistance() > 0) {
                    maxDistance = Math.min(maxDistance, wild.getFleeDistance() - FLEE_MARGIN);
                }
                if (actor.getType() != ActorType.PLAYER || !(actor instanceof EntityBackedBattleActor<?> trainer)) continue;
                if (trainer.getEntity() instanceof Entity entity && entity.level() == level) trainers.add(entity);
            }
        }

        for (Retreat retreat : RETREATS) {
            back = RETREAT_BACK * retreat.back();
            rise = user.getBbHeight() * RISE_BODIES * retreat.up();
            moving = hasRoom(trainers, maxDistance);
            if (!moving) continue;
            user.setNoGravity(true);
            return;
        }
    }

    private boolean hasRoom(List<Entity> trainers, double maxDistance) {
        for (int i = 1; i <= RETREAT_CHECKS; i++) {
            double tick = RETREAT_FROM + (RETREAT_TO - RETREAT_FROM) * i / (double) RETREAT_CHECKS;
            Vec3 offset = BurnsSkyTimeline.retreat(tick, dir, back, rise);
            if (!level.noCollision(user, user.getBoundingBox().move(offset))) return false;
            // Necrozma gets too far away and the battle ends without this
            for (Entity trainer : trainers) {
                if (trainer.position().distanceTo(startPos.add(offset)) >= maxDistance) return false;
            }
        }
        return true;
    }

    void sendStart() {
        Vec3 mouth = LightThatBurnsTheSky.mouth(user, dir);
        sendToViewers(new BurnsSkyPayload(user.getId(), targetId, mouth, dir, targetCentre, targetFeet, HIT - THROW));
    }

    private void sendToViewers(CustomPacketPayload payload) {
        for (ServerPlayer player : viewers) {
            if (!player.hasDisconnected() && player.level() == level) ServerPlayNetworking.send(player, payload);
        }
    }

    private Vec3 getHeldPos() {
        return BurnsSkyTimeline.getHeldPos(age, LightThatBurnsTheSky.mouth(user, dir), dir);
    }

    private Vec3 getBallPos() {
        if (age < THROW) return getHeldPos();
        return getThrownPos(age, releasePos, targetFeet);
    }

    boolean tick() {
        age++;
        if (age < HIT && user.isRemoved()) {
            finish();
            sendToViewers(new BurnsSkyStopPayload(user.getId()));
            future.complete(Unit.INSTANCE);
            return true;
        }

        if (age == 0) sendStart();
        if (moving) moveUser();
        if (age == THROW) releasePos = getHeldPos();
        if ((age < END || moving) && !user.isRemoved()) {
            float yaw = (float) (Mth.atan2(-dir.x, dir.z) * Mth.RAD_TO_DEG);
            user.setYRot(yaw);
            user.setYHeadRot(yaw);
            user.setYBodyRot(yaw);
        }
        for (LightThatBurnsTheSky.Cue cue : LightThatBurnsTheSky.SOUNDS) {
            if (cue.at() == age) playSound(cue);
        }
        moveLight();

        if (age < END) return false;
        future.complete(Unit.INSTANCE);
        if (moving && age < RETURN_TO) return false;
        finish();
        return true;
    }

    private void moveUser() {
        if (user.isRemoved() || user.position().distanceToSqr(lastPos) > 0.25) {
            moving = false;
            user.getBusyLocks().remove(this);
            if (!user.isRemoved()) user.setNoGravity(hadNoGravity);
            return;
        }
        lastPos = startPos.add(BurnsSkyTimeline.retreat(age, dir, back, rise));
        user.setPos(lastPos);
        user.setDeltaMovement(Vec3.ZERO);
    }

    private void playSound(LightThatBurnsTheSky.Cue cue) {
        Vec3 pos = targetFeet;
        if (age < BALL) pos = user.position();
        else if (age < HIT) pos = getBallPos();
        playSoundAt(pos, cue);
    }

    private void playSoundAt(Vec3 pos, LightThatBurnsTheSky.Cue cue) {
        SoundEvent sound = SoundEvent.createFixedRangeEvent(Wormholes.id("usum.se." + cue.sound()), SOUND_RANGE);
        OwnEncounters.runForViewerOf(level.getEntity(targetId),
                () -> level.playSound(null, pos.x, pos.y, pos.z, sound, SoundSource.NEUTRAL, 1f, cue.pitch()));
    }

    private void moveLight() {
        double radius = getBallRadius(age);
        if (radius <= 0 || age >= HIT) {
            clearLight();
            return;
        }
        BlockPos pos = BlockPos.containing(getBallPos().subtract(0, radius * BALL_OUTER, 0));
        if (pos.equals(lightPos)) return;
        clearLight();
        BlockState state = level.getBlockState(pos);
        if (!state.isAir()) return;
        level.setBlockAndUpdate(pos, Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, 15));
        lightPos = pos;
        replacedBlock = state;
    }

    private void clearLight() {
        if (lightPos != null && level.getBlockState(lightPos).is(Blocks.LIGHT)) level.setBlockAndUpdate(lightPos, replacedBlock);
        lightPos = null;
    }

    void finish() {
        clearLight();
        if (moving && !user.isRemoved()) {
            user.setPos(startPos);
            user.setNoGravity(hadNoGravity);
        }
        moving = false;
        user.getBusyLocks().remove(this);
    }
}
