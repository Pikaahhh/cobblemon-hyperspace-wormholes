package dev.hyperspacewormholes.wormholes.client.cinematic;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import dev.hyperspacewormholes.wormholes.client.NecrozmaWeakened;
import dev.hyperspacewormholes.wormholes.network.NecrozmaScenePayload;
import java.util.*;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

public final class NecrozmaSceneCinematic extends Cutscene {
    static final NecrozmaSceneCinematic SCENE = new NecrozmaSceneCinematic();
    static final double BODY_HEIGHT = 89 / 16.0;
    // Looks for blocks in the way every 6 frames. The camera would jump at each one if it didn't go by the worst of the
    // 3 checks on either side
    private static final int CHECK_STEP = 6;
    private static final int CHECK_SPREAD = 3;
    private static final double CLOSE_UP_RANGE = 14;
    private static final double MIN_SHARE = 0.15;
    private static final double MAX_FOV = 100;

    Vec3 base = Vec3.ZERO;
    float baseYaw;
    private final Map<Integer, Double> clearShares = new HashMap<>();
    private NecrozmaAct act = new NecrozmaPowerUp(this);
    private double clock;
    private double lastClock;

    boolean play(NecrozmaScenePayload payload) {
        PokemonEntity necrozma = findNecrozma(payload.entityId());
        if (necrozma == null) return false;
        boolean hasPlace = payload.pos() != null;
        NecrozmaAct next;
        if (payload.kind() == NecrozmaScenePayload.POWER_UP) next = new NecrozmaPowerUp(this);
        else next = new NecrozmaDefeat(this, hasPlace);
        CinematicScene loaded = CinematicScene.load("necrozma_" + next.name);
        if (loaded == null) return false;

        UltraBurstCinematic.SCENE.stop();
        begin(necrozma, loaded);
        act = next;
        clock = 0;
        lastClock = 0;
        if (hasPlace) setPlace(act.findPlace(payload.pos()), payload.yaw());
        else setPlace(act.findPlace(necrozma.position()), necrozma.yBodyRot);
        NecrozmaWeakened.release(necrozma.getId());
        act.start(necrozma);
        return true;
    }

    void setPlace(Vec3 base, float yaw) {
        this.base = base;
        baseYaw = yaw;
        clearShares.clear();
        cachedFrame = -1;
    }

    @Override
    double frame(float partialTick) {
        return Math.min(lastClock + (clock - lastClock) * partialTick, act.end);
    }

    Vec3 getBodyPos() {
        return base.add(0, BODY_HEIGHT * sizeFactor, 0);
    }

    boolean hasAura() {
        return act.hasAura();
    }

    // A beaten Necrozma hovers above its entity and gets moved down to the floor. It lands in the scene, stays there as
    // Ultra Necrozma until the server changes its form, and is the weakened one after that
    public static double getFloorOffset(Entity entity, float partialTick) {
        if (!SCENE.playing && !NecrozmaWeakened.isAnyOnFloor()) return 0;
        if (!(entity instanceof PokemonEntity necrozma)) return 0;
        double drawnY = Mth.lerp(partialTick, entity.yOld, entity.getY());
        if (SCENE.isFor(entity) && SCENE.act instanceof NecrozmaDefeat defeat) {
            double frame = SCENE.frame(partialTick);
            if (defeat.isOnFloor(frame)) return defeat.getFloorOffset(frame, getSizeFactor(necrozma), drawnY);
        }

        Double defeatedFloor = NecrozmaWeakened.getDefeatedFloor(entity.getId());
        if (defeatedFloor != null) return defeatedFloor - NecrozmaDefeat.LYING_SINK * getSizeFactor(necrozma) - drawnY;
        Double weakenedFloor = NecrozmaWeakened.getWeakenedFloor(entity.getId());
        if (weakenedFloor != null) return Math.min(0, weakenedFloor - drawnY);
        return 0;
    }

    boolean hides(Entity entity) {
        if (!playing) return false;
        if (entity instanceof Player) return act.hidesPlayers();
        return entity instanceof PokemonEntity && !isFor(entity);
    }

    @Override
    boolean isOver() {
        return clock > act.end;
    }

    @Override
    void tickScene(@Nullable PokemonEntity necrozma) {
        if (necrozma != null) act.followServer(necrozma);
        lastClock = clock;
        clock = act.getNextFrame(clock);
        if (necrozma != null) act.animate(necrozma, lastClock, clock);
        act.tick(lastClock);
    }

    @Override
    void releaseNecrozma(PokemonEntity necrozma) {
        act.release(necrozma);
    }

    @Override
    void onFinished() {
        act.finish();
    }

    private double getClearShare(double frame) {
        int shot = scene.getShot(frame);
        int from = scene.shotStart(shot);
        int to = Math.min(scene.shotEnd(shot), act.end + 1) - 1;
        double steps = (frame - from) / CHECK_STEP;
        int step = (int) steps;
        double share = Mth.catmullrom((float) (steps - step),
                getLowestShare(from, to, Math.max(step - 1, 0)),
                getLowestShare(from, to, step),
                getLowestShare(from, to, step + 1),
                getLowestShare(from, to, step + 2));
        return Mth.clamp(share, MIN_SHARE, 1);
    }

    private float getLowestShare(int from, int to, int step) {
        double lowest = 1;
        for (int i = step - CHECK_SPREAD; i <= step + CHECK_SPREAD; i++) {
            int frame = Mth.clamp(from + i * CHECK_STEP, from, to);
            lowest = Math.min(lowest, clearShares.computeIfAbsent(frame, this::findClearShare));
        }
        return (float) lowest;
    }

    private double findClearShare(int frame) {
        View view = act.getView(frame);
        return Fx.findClearShare(view.pos(), view.subject(), MIN_SHARE);
    }

    @Override
    View getCameraView(double frame) {
        View view = act.getView(frame);
        Vec3 pos = view.pos();
        double share = getClearShare(frame);
        double fov = view.fov();
        if (share < 1) {
            // Widens the view by as much as it moved in, and Necrozma stays the same size on screen
            pos = Fx.moveCloser(pos, view.subject(), share);
            double halfView = Math.tan(Math.toRadians(fov) / 2) / share;
            fov = Math.min(MAX_FOV, 2 * Math.toDegrees(Math.atan(halfView)));
        }
        pos = pos.add(act.getShake(frame));
        closeUp = pos.distanceTo(view.subject()) < CLOSE_UP_RANGE * Math.max(1, sizeFactor);
        return new View(pos, view.yaw(), view.pitch(), view.roll(), fov, view.subject());
    }

    void draw(WorldRenderContext context, float partialTick) {
        act.draw(context, frame(partialTick));
    }

    @Override
    void drawScreen(GuiGraphics g, double frame) {
        act.drawScreen(g, frame);
    }
}
