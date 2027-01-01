package dev.hyperspacewormholes.wormholes.ride;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import dev.hyperspacewormholes.wormholes.Wormholes;
import dev.hyperspacewormholes.wormholes.world.Zone;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

final class WildsShadow {
    private static final double REVEAL_RANGE = 14;
    private static final double NOTICE_RANGE = 8;
    private static final double RUN_SPEED = 0.4;
    private static final double LEAP_SPEED = 0.9;
    private static final double CIRCLE_HEIGHT = 40;
    private static final double CIRCLE_RADIUS = 10;
    private static final double CIRCLE_SPEED = 0.35;
    private static final double SWOOP_SINK_SPEED = 0.45;
    private static final double SWOOP_TURN = 2.5 * Math.PI;
    private static final double SWOOP_LEVEL_OUT_AT = 0.85;
    private static final double SWOOP_FACE_AT = 0.8;
    private static final float SWOOP_MAX_PITCH = 55;
    private static final float SWOOP_PITCH_CHANGE = 4;
    private static final int CROUCH_TICKS = 14;

    private static final Map<ResourceKey<Level>, HidingSpot> HIDING_SPOTS = Map.of(
            Wormholes.WILDS_CRAG, new HidingSpot(new Vec3(4122.5, 76, -5.5), new Vec3(4122.5, 76, -5.5), 4),
            Wormholes.WILDS_CAVE, new HidingSpot(new Vec3(8218.5, 67, -6.5), new Vec3(8219.5, 67, 0.5), 4),
            Wormholes.WILDS_WATER, new HidingSpot(new Vec3(12313.5, 76, -10.5), new Vec3(12313.5, 76, -7.5), 3));

    private record HidingSpot(Vec3 ledge, Vec3 edge, double leapHeight) {}

    final PokemonEntity entity;
    private final Vec3 spot;
    private int age;
    int leapTicks = -1;
    private double swoopStartHeight;
    private double swoopStartAngle;
    private UUID noticedPlayer;

    WildsShadow(PokemonEntity entity, Vec3 spot) {
        this.entity = entity;
        this.spot = spot;
    }

    static Vec3 getStartPos(ServerLevel level, Zone zone) {
        if (UltraZones.isSky(level)) return getCirclePos(zone.getStandingPos(zone.spot()), 0);
        return HIDING_SPOTS.get(level.dimension()).ledge();
    }

    boolean tickUntilDone() {
        if (entity.isRemoved()) return true;
        age++;
        if (leapTicks >= 0) leapTicks++;
        if (leapTicks < CROUCH_TICKS) {
            tickHiding();
            return false;
        }

        if (leapTicks == CROUCH_TICKS) {
            swoopStartHeight = entity.getY();
            swoopStartAngle = getCircleAngle();
        }
        int ticks = leapTicks - CROUCH_TICKS;
        boolean landed;
        if (UltraZones.isSky(level())) landed = tickSwoop(ticks);
        else landed = tickLeap(ticks);
        if (landed) land();
        return landed;
    }

    private void tickHiding() {
        Player near = OwnEncounters.getNearestPlayer(entity, entity.position(), -1);
        tickIdle(near);
        if (leapTicks >= 0 || near == null) return;

        boolean nearSpot = near.distanceToSqr(spot) < REVEAL_RANGE * REVEAL_RANGE;
        boolean nearShadow = near.distanceToSqr(entity) < NOTICE_RANGE * NOTICE_RANGE;
        if (!nearSpot && !nearShadow) return;
        leapTicks = 0;
        noticedPlayer = near.getUUID();
        WormholeSounds.playCry(entity);
    }

    private void tickIdle(@Nullable Player near) {
        if (UltraZones.isSky(level())) {
            double angle = getCircleAngle();
            WildsShadows.place(entity, getCirclePos(spot, angle), (float) (angle * Mth.RAD_TO_DEG));
            return;
        }
        Vec3 ledge = HIDING_SPOTS.get(level().dimension()).ledge();
        float yaw = near != null ? WildsShadows.getYawTo(ledge, near.position()) : entity.getYRot();
        WildsShadows.place(entity, ledge, yaw);
    }

    private boolean tickLeap(int ticks) {
        HidingSpot hidingSpot = HIDING_SPOTS.get(level().dimension());
        Vec3 ledge = hidingSpot.ledge();
        Vec3 edge = hidingSpot.edge();
        int runTicks = (int) Math.ceil(ledge.distanceTo(edge) / RUN_SPEED);
        if (ticks < runTicks) {
            WildsShadows.place(entity, ledge.lerp(edge, ticks / (double) runTicks), WildsShadows.getYawTo(ledge, edge));
            return false;
        }
        if (ticks == runTicks && isWater(level(), edge)) {
            OwnEncounters.runForViewerOf(entity, () -> playSplash(level(), edge));
        }

        double leapLength = Math.max(1, Math.ceil(edge.distanceTo(spot) / LEAP_SPEED));
        double progress = Math.min(1, (ticks - runTicks) / leapLength);
        double height = hidingSpot.leapHeight() * 4 * progress * (1 - progress);
        WildsShadows.place(entity, edge.lerp(spot, progress).add(0, height, 0), WildsShadows.getYawTo(edge, spot));
        return progress >= 1;
    }

    private boolean tickSwoop(int ticks) {
        double length = Math.ceil(CIRCLE_HEIGHT / SWOOP_SINK_SPEED);
        double progress = Math.min(1, ticks / length);
        Vec3 pos = getSwoopPos(progress, length);
        Vec3 previousPos = getSwoopPos(Math.max(0, (ticks - 1) / length), length);
        Vec3 velocity = pos.subtract(previousPos);

        float yaw = entity.getYRot();
        if (velocity.horizontalDistanceSqr() > 1e-4) yaw = WildsShadows.getYawTo(previousPos, pos);
        Player near = level().getPlayerByUUID(noticedPlayer);
        if (near != null && progress > SWOOP_FACE_AT) {
            float turned = (float) smooth((progress - SWOOP_FACE_AT) / (1 - SWOOP_FACE_AT));
            yaw = Mth.rotLerp(turned, yaw, WildsShadows.getYawTo(pos, near.position()));
        }

        float divePitch = 0;
        if (progress < 1) {
            double angle = -Mth.atan2(velocity.y, velocity.horizontalDistance()) * Mth.RAD_TO_DEG;
            divePitch = (float) Mth.clamp(angle, 0, SWOOP_MAX_PITCH);
        }
        WildsShadows.place(entity, pos, yaw, Mth.approach(entity.getXRot(), divePitch, SWOOP_PITCH_CHANGE));
        return progress >= 1;
    }

    private Vec3 getSwoopPos(double progress, double length) {
        double circled = CIRCLE_SPEED / CIRCLE_RADIUS * length;
        double angle = swoopStartAngle + circled * progress + (SWOOP_TURN - circled) * smooth(progress);
        double radius = CIRCLE_RADIUS * (1 - smooth(progress));
        double height = (swoopStartHeight - spot.y) * (1 - smooth(Math.min(1, progress / SWOOP_LEVEL_OUT_AT)));
        return spot.add(Math.cos(angle) * radius, height, Math.sin(angle) * radius);
    }

    private static double smooth(double progress) {
        return progress * progress * (3 - 2 * progress);
    }

    private static Vec3 getCirclePos(Vec3 spot, double angle) {
        return spot.add(Math.cos(angle) * CIRCLE_RADIUS, CIRCLE_HEIGHT, Math.sin(angle) * CIRCLE_RADIUS);
    }

    private void land() {
        OwnEncounters.runForViewerOf(entity, () -> {
            if (isWater(level(), spot)) playSplash(level(), spot);
            else WildsShadows.playThud(level(), spot, 1.5f, 0.8f, 16, 0.6, 0.05);
        });
        Player near = level().getPlayerByUUID(noticedPlayer);
        if (near == null || !near.isAlive() || near.isSpectator()) {
            near = OwnEncounters.getNearestPlayer(entity, spot, -1);
        }
        if (near != null) WildsShadows.place(entity, spot, WildsShadows.getYawTo(spot, near.position()));
        WildsShadows.reveal(entity);
    }

    private static boolean isWater(ServerLevel level, Vec3 pos) {
        return level.getFluidState(BlockPos.containing(pos)).is(FluidTags.WATER);
    }

    private static void playSplash(ServerLevel level, Vec3 pos) {
        level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.GENERIC_SPLASH, SoundSource.NEUTRAL, 1.2f, 1f);
        level.sendParticles(ParticleTypes.SPLASH, pos.x, pos.y + 0.9, pos.z, 40, 0.8, 0.2, 0.8, 0.2);
    }

    private ServerLevel level() {
        return (ServerLevel) entity.level();
    }

    private double getCircleAngle() {
        return age * CIRCLE_SPEED / CIRCLE_RADIUS;
    }
}
