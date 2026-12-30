package dev.hyperspacewormholes.wormholes.client.cinematic;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import dev.hyperspacewormholes.wormholes.client.cinematic.CinematicScene.Sample;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.phys.Vec3;

abstract class NecrozmaAct {
    final NecrozmaSceneCinematic cutscene;
    final String name;
    final int end;

    NecrozmaAct(NecrozmaSceneCinematic cutscene, String name, int end) {
        this.cutscene = cutscene;
        this.name = name;
        this.end = end;
    }

    abstract void start(PokemonEntity necrozma);
    abstract void tick(double frame);
    abstract boolean hidesPlayers();
    abstract Cutscene.View getView(double frame);
    abstract Vec3 getShake(double frame);
    abstract void drawScreen(GuiGraphics g, double frame);

    void draw(WorldRenderContext context, double frame) {}

    void followServer(PokemonEntity necrozma) {}

    void release(PokemonEntity necrozma) {}

    void finish() {}

    Vec3 findPlace(Vec3 pos) {
        return pos;
    }

    boolean hasAura() {
        return false;
    }

    double getNextFrame(double frame) {
        return Math.min(frame + Cutscene.FRAMES_PER_TICK, end + 1);
    }

    void animate(PokemonEntity necrozma, double from, double to) {
        cutscene.motion.play(necrozma, name, (float) (from / Cutscene.FRAMES_PER_SECOND), true);
    }

    Vec3 getCameraPos(Sample sample, double frame) {
        double scale = cutscene.scene.scale(frame) * cutscene.sizeFactor;
        return Cutscene.getCameraPos(sample, cutscene.base, cutscene.baseYaw, scale);
    }

    Cutscene.View createView(Sample sample, Vec3 pos, Vec3 subject) {
        return new Cutscene.View(pos, cutscene.baseYaw + sample.yaw(), sample.pitch(), sample.roll(), sample.fov(), subject);
    }
}
