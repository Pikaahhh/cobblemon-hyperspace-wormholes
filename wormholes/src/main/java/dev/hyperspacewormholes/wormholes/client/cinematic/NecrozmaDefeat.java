package dev.hyperspacewormholes.wormholes.client.cinematic;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import dev.hyperspacewormholes.wormholes.Wormholes;
import dev.hyperspacewormholes.wormholes.client.NecrozmaWeakened;
import dev.hyperspacewormholes.wormholes.client.cinematic.CinematicScene.Sample;
import dev.hyperspacewormholes.wormholes.zmove.BurnsSkyTimeline;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.phys.Vec3;

final class NecrozmaDefeat extends NecrozmaAct {
    static final int END = 410;
    static final double LYING_SINK = 4.1;
    private static final double FALL_SINK = 2.4;
    private static final int LAND_FROM = 84, LAND_TO = 100;
    private static final int FALL_FROM = 56;
    private static final int FALL_TO = 146;
    private static final int FORM_CHANGE_FRAME = 297;
    private static final int MAX_FORM_WAIT = 120;
    private static final double MAX_DRIFT = 0.5;

    private final boolean isPlaceFixed;
    private boolean hasChangedForm;
    private double waited;

    NecrozmaDefeat(NecrozmaSceneCinematic cutscene, boolean isPlaceFixed) {
        super(cutscene, "defeat", END);
        this.isPlaceFixed = isPlaceFixed;
    }

    boolean isOnFloor(double frame) {
        return hasChangedForm || frame >= LAND_FROM;
    }

    @Override
    Vec3 findPlace(Vec3 pos) {
        return new Vec3(pos.x, NecrozmaWeakened.findFloor(Minecraft.getInstance().level, pos), pos.z);
    }

    @Override
    void start(PokemonEntity necrozma) {
        UltraAura.setPowered(necrozma, false);
        DefeatEffects.start(necrozma, cutscene.sizeFactor);
        holdInPlace(necrozma, 0, 0);
    }

    @Override
    void followServer(PokemonEntity necrozma) {
        if (!hasChangedForm && !necrozma.getEntityData().get(PokemonEntity.getASPECTS()).contains("ultra-fusion")) {
            hasChangedForm = true;
            cutscene.motion.stop(necrozma);
            NecrozmaWeakened.startWeakened(necrozma, cutscene.baseYaw, cutscene.base.y);
        }
        if (isPlaceFixed) return;

        Vec3 base = cutscene.base;
        Vec3 synced = necrozma.getPositionCodec().decode(0, 0, 0);
        boolean isClose = Math.abs(synced.x - base.x) < MAX_DRIFT
                && Math.abs(synced.y - base.y) < 2 * MAX_DRIFT
                && Math.abs(synced.z - base.z) < MAX_DRIFT;
        if (isClose) return;
        Vec3 moved = findPlace(synced);
        if (moved.distanceTo(base) >= MAX_DRIFT) cutscene.setPlace(moved, necrozma.lerpTargetYRot());
    }

    // The server is the one that turns it back into normal Necrozma, but don't get stuck here if it never does
    @Override
    double getNextFrame(double frame) {
        if (hasChangedForm || frame < FORM_CHANGE_FRAME || waited >= MAX_FORM_WAIT) return super.getNextFrame(frame);
        waited += Cutscene.FRAMES_PER_TICK;
        return frame;
    }

    @Override
    void animate(PokemonEntity necrozma, double from, double to) {
        holdInPlace(necrozma, from, to);
        if (hasChangedForm) return;
        super.animate(necrozma, from, to);
        DefeatEffects.updateDim(necrozma, from);
    }

    private void holdInPlace(PokemonEntity necrozma, double from, double to) {
        if (cutscene.scene.getShot(to) != cutscene.scene.getShot(from)) from = to;
        Cutscene.moveNecrozma(necrozma, getPosAt(from), getPosAt(to), cutscene.baseYaw, cutscene.baseYaw);
        necrozma.setDeltaMovement(Vec3.ZERO);
    }

    private Vec3 getPosAt(double frame) {
        return cutscene.base.add(0, getHover(frame), 0);
    }

    private double getHover(double frame) {
        if (hasChangedForm) return 0;
        return cutscene.scene.getHover(frame) * cutscene.sizeFactor;
    }

    @Override
    void tick(double frame) {
        DefeatEffects.tick(frame, cutscene.base);
    }

    double getFloorOffset(double frame, float size, double drawnY) {
        if (hasChangedForm) return Math.min(0, cutscene.base.y - drawnY);
        double sink = frame >= FALL_TO ? LYING_SINK : FALL_SINK;
        double floor = cutscene.base.y - sink * size;
        return (floor - drawnY) * BurnsSkyTimeline.smooth((frame - LAND_FROM) / (LAND_TO - LAND_FROM));
    }

    @Override
    boolean hidesPlayers() {
        double frame = cutscene.frame(0);
        return cutscene.closeUp || frame >= FALL_FROM && frame < FALL_TO;
    }

    @Override
    Cutscene.View getView(double frame) {
        Sample sample = cutscene.scene.getSample(frame, false);
        double height = (NecrozmaSceneCinematic.BODY_HEIGHT * cutscene.sizeFactor + getHover(frame)) * 0.85;
        Vec3 subject = cutscene.base.add(0, Math.max(0.6, height), 0);
        return createView(sample, getCameraPos(sample, frame), subject);
    }

    @Override
    Vec3 getShake(double frame) {
        return DefeatEffects.getShake(frame);
    }

    @Override
    void drawScreen(GuiGraphics g, double frame) {
        DefeatEffects.drawScreen(g, frame);
    }

    @Override
    void release(PokemonEntity necrozma) {
        holdInPlace(necrozma, END, END);
        if (!hasChangedForm) NecrozmaWeakened.keepDefeated(necrozma, getPosAt(END), cutscene.baseYaw, cutscene.base.y);
    }

    @Override
    void finish() {
        DefeatEffects.stop();
        Wormholes.LOGGER.debug("[necrozma] defeat scene over on this client, camera handed back ({})",
                hasChangedForm ? "base form" : "still Ultra Necrozma, held down");
    }
}
