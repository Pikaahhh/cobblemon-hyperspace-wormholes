package dev.hyperspacewormholes.wormholes.client.render;

import com.mojang.blaze3d.systems.RenderSystem;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.FogRenderer;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent.Stage;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Matrix4fStack;

public final class RenderStages {
    private static float fogStart;
    private static boolean keepingFog;

    public static void start(Consumer<RenderLevelStageEvent> draw) {
        at(Stage.AFTER_SKY, draw);
    }

    public static void beforeEntities(Consumer<RenderLevelStageEvent> draw) {
        at(Stage.AFTER_CUTOUT_BLOCKS, draw);
    }

    public static void afterEntities(Consumer<RenderLevelStageEvent> draw) {
        at(Stage.AFTER_ENTITIES, draw);
    }

    public static void beforeDebug(Consumer<RenderLevelStageEvent> draw) {
        at(Stage.AFTER_BLOCK_ENTITIES, draw);
    }

    public static void finished(Consumer<RenderLevelStageEvent> draw) {
        at(Stage.AFTER_LEVEL, draw);
    }

    public static void afterTranslucent(Consumer<RenderLevelStageEvent> draw) {
        at(Stage.AFTER_PARTICLES, event -> {
            if (!Minecraft.useShaderTransparency()) {
                draw.accept(event);
                return;
            }
            // Fabulous graphics are still drawing to the particle target here
            Minecraft mc = Minecraft.getInstance();
            mc.getMainRenderTarget().bindWrite(false);
            draw.accept(event);
            mc.levelRenderer.getParticlesTarget().bindWrite(false);
        });
    }

    // NeoForge already took the camera and fog away and we still need them
    public static void last(Consumer<RenderLevelStageEvent> draw) {
        if (!keepingFog) at(Stage.AFTER_WEATHER, event -> fogStart = RenderSystem.getShaderFogStart());
        keepingFog = true;
        at(Stage.AFTER_LEVEL, event -> {
            Matrix4fStack modelView = RenderSystem.getModelViewStack();
            modelView.pushMatrix();
            modelView.mul(event.getModelViewMatrix());
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setShaderFogStart(fogStart);
            try {
                draw.accept(event);
            } finally {
                modelView.popMatrix();
                RenderSystem.applyModelViewMatrix();
                FogRenderer.setupNoFog();
            }
        });
    }

    private static void at(Stage stage, Consumer<RenderLevelStageEvent> draw) {
        NeoForge.EVENT_BUS.addListener(RenderLevelStageEvent.class, event -> {
            if (event.getStage() == stage) draw.accept(event);
        });
    }
}
