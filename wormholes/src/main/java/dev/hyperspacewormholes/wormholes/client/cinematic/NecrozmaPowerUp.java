package dev.hyperspacewormholes.wormholes.client.cinematic;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import dev.hyperspacewormholes.wormholes.client.cinematic.CinematicScene.Sample;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.phys.Vec3;

final class NecrozmaPowerUp extends NecrozmaAct {
    private static final int END = 409;

    NecrozmaPowerUp(NecrozmaSceneCinematic cutscene) {
        super(cutscene, "power_up", END);
    }

    @Override
    void start(PokemonEntity necrozma) {
        UltraAura.setPowered(necrozma, true);
        PowerUpEffects.start(cutscene.sizeFactor);
    }

    @Override
    void tick(double frame) {
        PowerUpEffects.tick(frame);
    }

    @Override
    boolean hidesPlayers() {
        return true;
    }

    @Override
    boolean hasAura() {
        return cutscene.frame(0) >= PowerUpEffects.AURA_FRAME;
    }

    @Override
    Cutscene.View getView(double frame) {
        // It stays where it was in the fight, so the camera has to come down by as much as it flies up in the game
        Sample sample = cutscene.scene.getSample(frame, true);
        Vec3 pos = getCameraPos(sample, frame).add(0, -sample.hover() * cutscene.sizeFactor, 0);
        return createView(sample, pos, cutscene.getBodyPos());
    }

    @Override
    Vec3 getShake(double frame) {
        return PowerUpEffects.getShake(frame);
    }

    @Override
    void draw(WorldRenderContext context, double frame) {
        PowerUpEffects.draw(context, cutscene.getBodyPos(), frame);
    }

    @Override
    void drawScreen(GuiGraphics g, double frame) {
        PowerUpEffects.drawScreen(g, frame);
    }
}
