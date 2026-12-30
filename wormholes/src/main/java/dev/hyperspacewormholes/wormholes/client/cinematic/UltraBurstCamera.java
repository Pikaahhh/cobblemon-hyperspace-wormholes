package dev.hyperspacewormholes.wormholes.client.cinematic;

import dev.hyperspacewormholes.wormholes.client.cinematic.CinematicScene.Sample;
import dev.hyperspacewormholes.wormholes.client.cinematic.Cutscene.View;
import dev.hyperspacewormholes.wormholes.client.cinematic.UltraBurstCinematic.Key;
import dev.hyperspacewormholes.wormholes.zmove.BurnsSkyTimeline;
import java.util.*;
import java.util.stream.IntStream;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

// Follows the camera from Ultra Sun and Ultra Moon, but keeps it out of the ground and out of the dome
final class UltraBurstCamera {
    private static final int OPENING_TO = 97;
    private static final int INSIDE_DOME_SHOT = 173;
    private static final double MAX_LIFT = 12;
    private static final double LIFT_STEP = 0.25;
    private static final double MIN_SHARE = 0.2;
    private static final double MIN_DOME_RADII_AWAY = 1.45;
    private static final int CHECK_STEP = 3;
    private static final Key[] DUSK_LOOK_UP = {new Key(528, 0), new Key(568, 13.5)};
    private static final Key[] DAWN_LOOK_UP = {new Key(536, 0), new Key(568, 7.2)};

    private final UltraBurstCinematic burst;
    // These are worked out once for a whole shot, or the camera would jump around during it
    private final Map<Integer, Double> liftOfShot = new HashMap<>();
    private final Map<Integer, Double> pushOfShot = new HashMap<>();
    private final Map<Integer, Double> pullOfShot = new HashMap<>();

    UltraBurstCamera(UltraBurstCinematic burst) {
        this.burst = burst;
    }

    void reset() {
        liftOfShot.clear();
        pushOfShot.clear();
        pullOfShot.clear();
    }

    View getView(double frame) {
        View view = getPulledView(frame);
        double lift = liftOfShot.computeIfAbsent(burst.scene.getShot(frame),
                shot -> getCheckedFrames(shot).mapToDouble(this::findLift).max().getAsDouble());
        if (lift <= 0) return view;
        double distance = Math.max(1, view.pos().distanceTo(view.subject()));
        float yaw = view.yaw() * Mth.DEG_TO_RAD;
        float pitch = view.pitch() * Mth.DEG_TO_RAD;
        Vec3 direction = new Vec3(-Mth.sin(yaw) * Mth.cos(pitch), -Mth.sin(pitch), Mth.cos(yaw) * Mth.cos(pitch));
        Vec3 target = view.pos().add(direction.scale(distance));
        Vec3 pos = view.pos().add(0, lift, 0);
        return new View(pos, getYawTo(pos, target), getPitchTo(pos, target), view.roll(), view.fov(), view.subject());
    }

    private IntStream getCheckedFrames(int shot) {
        int end = burst.scene.shotEnd(shot);
        IntStream frames = IntStream.iterate(burst.scene.shotStart(shot), frame -> frame < end, frame -> frame + CHECK_STEP);
        return IntStream.concat(frames, IntStream.of(end - 1));
    }

    private double findLift(int frame) {
        View view = getPulledView(frame);
        double lift = 0;
        while (lift < MAX_LIFT && Fx.isHidden(view.pos().add(0, lift, 0), view.subject())) lift += LIFT_STEP;
        return lift;
    }

    private View getPulledView(double frame) {
        View view = getGameView(frame);
        if (!burst.scene.onPlayer(frame)) return view;
        double share = pullOfShot.computeIfAbsent(burst.scene.getShot(frame),
                shot -> getCheckedFrames(shot).mapToDouble(this::findClearShare).min().getAsDouble());
        if (share >= 1) return view;
        return view.movedTo(Fx.moveCloser(view.pos(), view.subject(), share));
    }

    private double findClearShare(int frame) {
        View view = getGameView(frame);
        return Fx.findClearShare(view.pos(), view.subject(), MIN_SHARE);
    }

    private View getGameView(double frame) {
        Sample sample = burst.scene.getSample(frame, false);
        if (!burst.scene.onPlayer(frame)) return getBossView(frame, sample);
        if (frame < OPENING_TO) return getOpeningView(frame, sample);
        return getPlayerView(frame, sample);
    }

    private View getOpeningView(double frame, Sample sample) {
        double t = BurnsSkyTimeline.smooth(frame / OPENING_TO);
        Vec3 ahead = burst.bossPos.subtract(burst.playerPos).multiply(1, 0, 1);
        if (ahead.lengthSqr() < 1e-4) ahead = new Vec3(0, 0, 1);
        else ahead = ahead.normalize();
        Vec3 pos = burst.playerPos.subtract(ahead.scale(Mth.lerp(t, 2.4, 4.4))).add(0, Mth.lerp(t, 2.4, 2.7), 0);
        Vec3 dome = burst.bossPos.add(0, burst.getDomeRadius() * 0.12, 0);
        return new View(pos, getYawTo(pos, dome), getPitchTo(pos, dome), sample.roll(), sample.fov(), getPlayerChest());
    }

    private View getPlayerView(double frame, Sample sample) {
        Vec3 pos = Cutscene.getCameraPos(sample, burst.playerPos, burst.playerYaw, burst.scene.scale(frame));
        double gameHover = burst.scene.getHover(frame) * burst.sizeFactor;
        Vec3 gamePos = burst.bossPos.add(0, burst.bossHeight * 0.5 + gameHover, 0);
        Vec3 ourPos = gamePos.add(0, getHoverDifference(frame), 0);
        float pitch = sample.pitch() + (getPitchTo(pos, ourPos) - getPitchTo(pos, gamePos));
        if (burst.scene.getShot(frame) == burst.scene.getShot(UltraBurstCinematic.HIDE_PLAYER_FROM)) {
            pitch -= (float) UltraBurstCinematic.easeKeys(burst.isDawn ? DAWN_LOOK_UP : DUSK_LOOK_UP, frame);
        }
        return new View(pos, burst.playerYaw + sample.yaw(), pitch, sample.roll(), sample.fov(), getPlayerChest());
    }

    private Vec3 getPlayerChest() {
        return burst.playerPos.add(0, 1.2, 0);
    }

    private View getBossView(double frame, Sample sample) {
        int shot = burst.scene.getShot(frame);
        float yaw = burst.getBossYaw(frame);
        double scale = burst.scene.scale(frame) * burst.sizeFactor;
        Vec3 pos = Cutscene.getCameraPos(sample, burst.bossPos, yaw, scale);
        if (frame < UltraBurstCinematic.CORE_GONE_FRAME && burst.scene.shotStart(shot) != INSIDE_DOME_SHOT) {
            double push = pushOfShot.computeIfAbsent(shot, k -> getDomePush(k, yaw, scale));
            pos = Fx.moveCloser(pos, burst.getDomePos(yaw, 0), push);
        }
        pos = pos.add(0, getHoverDifference(frame), 0);
        Vec3 subject = burst.bossPos.add(0, burst.bossHeight * 0.5 + burst.getHover(frame) * burst.sizeFactor, 0);
        return new View(pos, yaw + sample.yaw(), sample.pitch(), sample.roll(), sample.fov(), subject);
    }

    private double getDomePush(int shot, float yaw, double scale) {
        Sample first = burst.scene.getSample(burst.scene.shotStart(shot), false);
        Vec3 dome = burst.getDomePos(yaw, 0);
        double distance = Cutscene.getCameraPos(first, burst.bossPos, yaw, scale).distanceTo(dome);
        if (distance < 1e-3) return 1;
        return Math.max(1, MIN_DOME_RADII_AWAY * burst.getDomeRadius() / distance);
    }

    private double getHoverDifference(double frame) {
        return (burst.getHover(frame) - burst.scene.getHover(frame)) * burst.sizeFactor;
    }

    static float getYawTo(Vec3 from, Vec3 to) {
        return (float) (Mth.atan2(from.x - to.x, to.z - from.z) * Mth.RAD_TO_DEG);
    }

    private static float getPitchTo(Vec3 from, Vec3 to) {
        return (float) (-Mth.atan2(to.y - from.y, to.subtract(from).horizontalDistance()) * Mth.RAD_TO_DEG);
    }
}
