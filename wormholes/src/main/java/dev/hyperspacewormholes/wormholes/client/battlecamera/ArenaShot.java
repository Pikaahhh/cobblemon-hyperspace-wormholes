package dev.hyperspacewormholes.wormholes.client.battlecamera;

import static dev.hyperspacewormholes.wormholes.client.battlecamera.ShotFraming.UP;

import dev.hyperspacewormholes.wormholes.Wormholes;
import dev.hyperspacewormholes.wormholes.boss.BossCamera;
import dev.hyperspacewormholes.wormholes.client.BossClient;
import dev.hyperspacewormholes.wormholes.client.battlecamera.BattleCamera.Pose;
import dev.hyperspacewormholes.wormholes.zmove.BurnsSkyTimeline;
import java.util.*;
import java.util.stream.*;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.*;
import org.jetbrains.annotations.Nullable;

// The camera for one boss fight. There are three kinds of shot.
// PLACED is the camera from the boss's own file. It moves with the boss and only widens for Light That Burns the Sky.
// WIDE is for bosses without one. It shows the whole arena and never moves again.
// NECROZMA is for Necrozma without one. It fits everyone in and widens when someone leaves the screen.
final class ArenaShot {
    private static final double PITCH = 15, FOV = 42;
    private static final double WIDE_PITCH = 18, WIDE_FOV = 55;
    private static final double STILL_DISTANCE = 0.04, MOVED_DISTANCE = 1.0;
    private static final double MAX_HEIGHT_CHANGE = 2.0;
    private static final double TILT = 0.05;
    private static final int SETTLE_TICKS = 10;
    private static final int CHECK_TICKS = 20;
    private static final double WIDEN_TICKS = 10, EASE_OUT_TICKS = 20, EASE_BACK_TICKS = 30;

    private enum Kind { PLACED, WIDE, NECROZMA }

    private final Set<Integer> bossIds;
    private Kind kind;
    private boolean isWideStage;
    private @Nullable ArenaStage stage;
    private @Nullable BossCamera placedCamera;
    private final List<AABB> extraBoxes = new ArrayList<>();

    private Vec3 lastBossPos;
    private boolean inFlight;
    private int stillTicks;
    private int calmTicks;
    private int ticksSinceCheck;

    private Pose basePose;
    private Pose startPose;
    private @Nullable Pose targetPose;
    private double easeStart;
    private double easeTicks;

    ArenaShot(List<Entity> bosses) {
        bossIds = getIds(bosses);
        isWideStage = bosses.stream().noneMatch(ArenaStage::isNecrozma);
    }

    private static Set<Integer> getIds(List<Entity> bosses) {
        return bosses.stream().map(Entity::getId).collect(Collectors.toSet());
    }

    boolean isFor(List<Entity> bosses) {
        return getIds(bosses).equals(bossIds);
    }

    boolean staysPut(List<Entity> bosses) {
        return switch (kind) {
            case PLACED -> bosses.isEmpty();
            case WIDE -> true;
            case NECROZMA -> false;
        };
    }

    void tick(Minecraft mc, List<Entity> bosses, Collection<Entity> allies, boolean burns, @Nullable AABB ball, double now) {
        Entity boss = bosses.getFirst();
        BossCamera camera = BossClient.getCamera(boss);
        if (camera != null) kind = Kind.PLACED;
        else kind = isWideStage ? Kind.WIDE : Kind.NECROZMA;

        boolean moved = updateMovement(kind == Kind.PLACED ? boss.position() : getMiddle(bosses), burns);
        if (moved) {
            if (camera != null) isWideStage = camera.facing() == BossCamera.Facing.TRAINERS;
            stage = new ArenaStage(mc, bosses, allies, lastBossPos, isWideStage);
        }
        if (moved || camera != null && !camera.equals(placedCamera)) {
            startShot(mc, boss, camera, now);
            return;
        }

        List<AABB> needed = new ArrayList<>();
        if (kind != Kind.PLACED) bosses.forEach(entity -> needed.add(stage.getDrawnBox(entity, entity.position())));
        if (burns && !inFlight) {
            inFlight = true;
            extraBoxes.addAll(stage.getFlightBoxes(boss));
            widen(mc, needed, EASE_OUT_TICKS, now);
            return;
        }
        inFlight = burns;
        if (ball != null) needed.add(ball);
        if (!ShotFraming.areInFrame(mc, targetPose, needed)) {
            widen(mc, needed, WIDEN_TICKS, now);
            return;
        }
        if (burns) return;
        if (!extraBoxes.isEmpty()) easeBackWhenCalm(mc, needed, now);
        else if (kind != Kind.PLACED) widenForAllies(mc, allies, now);
    }

    private static Vec3 getMiddle(List<Entity> bosses) {
        return bosses.stream().map(Entity::position).reduce(Vec3.ZERO, Vec3::add).scale(1.0 / bosses.size());
    }

    private boolean updateMovement(Vec3 bossPos, boolean burns) {
        boolean still = !burns && stage != null && bossPos.distanceTo(lastBossPos) < STILL_DISTANCE;
        stillTicks = still ? stillTicks + 1 : 0;
        lastBossPos = bossPos;
        if (stage == null) return true;
        return stillTicks >= SETTLE_TICKS && bossPos.distanceTo(stage.bossPos) > MOVED_DISTANCE
                && Math.abs(bossPos.y - stage.bossPos.y) < MAX_HEIGHT_CHANGE;
    }

    private void startShot(Minecraft mc, Entity boss, @Nullable BossCamera camera, double now) {
        basePose = camera != null ? getPlacedPose(camera, boss) : getPoseAround(mc, List.of());
        placedCamera = camera;
        extraBoxes.clear();
        inFlight = false;
        Pose from = kind == Kind.PLACED && targetPose != null ? getPose(now) : basePose;
        easeTo(from, basePose, EASE_BACK_TICKS, now);
        Wormholes.LOGGER.debug("[battlecam] {} shot of {} at {} looking {}, fov {}", getShotName(), boss.getName().getString(),
                targetPose.pos(), targetPose.look(), targetPose.fov());
    }

    private Pose getPlacedPose(BossCamera camera, Entity boss) {
        Vec3 front = camera.facing() == BossCamera.Facing.WORLD ? new Vec3(0, 0, 1) : stage.trainerDir;
        Vec3 look = camera.look() != null ? camera.look() : new Vec3(0, boss.getBbHeight() / 2, 0);
        if (look.subtract(camera.position()).horizontalDistance() < TILT) look = look.add(0, 0, -TILT);
        return new Pose(toWorldPos(front, camera.position()), toWorldPos(front, look), UP, camera.fov());
    }

    private Vec3 toWorldPos(Vec3 front, Vec3 offset) {
        return stage.bossPos.add(front.z * offset.x + front.x * offset.z, offset.y, -front.x * offset.x + front.z * offset.z);
    }

    private Pose getPoseAround(Minecraft mc, List<AABB> extra) {
        double pitch = Math.toRadians(kind == Kind.WIDE ? WIDE_PITCH : PITCH);
        double fov = kind == Kind.WIDE ? WIDE_FOV : FOV;
        Vec3 forward = stage.trainerDir.scale(-Math.cos(pitch)).add(0, -Math.sin(pitch), 0).normalize();
        return ShotFraming.fit(mc, forward, fov, Stream.concat(stage.mainBoxes.stream(), extra.stream()).toList());
    }

    private void widen(Minecraft mc, List<AABB> boxes, double ticks, double now) {
        calmTicks = 0;
        extraBoxes.addAll(boxes);
        Pose widened = kind == Kind.PLACED ? getWidenedPose(mc) : getPoseAround(mc, extraBoxes);
        easeTo(getPose(now), widened, ticks, now);
        Wormholes.LOGGER.debug("[battlecam] {} shot widened to {}", getShotName(), targetPose.pos());
    }

    private Pose getWidenedPose(Minecraft mc) {
        if (ShotFraming.areInFrame(mc, basePose, extraBoxes)) return basePose;
        List<AABB> all = Stream.concat(stage.mainBoxes.stream(), extraBoxes.stream()).toList();
        return ShotFraming.fit(mc, basePose.look().subtract(basePose.pos()).normalize(), basePose.fov(), all);
    }

    private void easeBackWhenCalm(Minecraft mc, List<AABB> needed, double now) {
        boolean calm = stillTicks > 0 && ShotFraming.areInFrame(mc, basePose, needed);
        calmTicks = calm ? calmTicks + 1 : 0;
        if (calmTicks < SETTLE_TICKS) return;
        extraBoxes.clear();
        easeTo(getPose(now), basePose, EASE_BACK_TICKS, now);
        Wormholes.LOGGER.debug("[battlecam] {} shot back to {}", getShotName(), targetPose.pos());
    }

    private void widenForAllies(Minecraft mc, Collection<Entity> allies, double now) {
        ticksSinceCheck++;
        if (ticksSinceCheck < CHECK_TICKS) return;
        ticksSinceCheck = 0;
        for (Entity entity : allies) {
            if (!stage.contains(entity) || ShotFraming.isInFrame(mc, targetPose, entity.getBoundingBox())) continue;
            stage.mainBoxes.add(entity.getBoundingBox());
            basePose = getPoseAround(mc, List.of());
            easeTo(getPose(now), basePose, EASE_BACK_TICKS, now);
            Wormholes.LOGGER.debug("[battlecam] arena shot widened for {} to {}", entity.getName().getString(), targetPose.pos());
            return;
        }
    }

    private String getShotName() {
        return kind == Kind.PLACED ? "placed" : "arena";
    }

    private void easeTo(Pose shown, Pose target, double ticks, double now) {
        startPose = shown;
        targetPose = target;
        easeStart = now;
        easeTicks = ticks;
    }

    Pose getPose(double now) {
        double t = (now - easeStart) / easeTicks;
        if (t >= 1) return targetPose;
        double e = BurnsSkyTimeline.smooth(t);
        return new Pose(startPose.pos().lerp(targetPose.pos(), e), startPose.look().lerp(targetPose.look(), e), UP,
                Mth.lerp(e, startPose.fov(), targetPose.fov()));
    }
}
