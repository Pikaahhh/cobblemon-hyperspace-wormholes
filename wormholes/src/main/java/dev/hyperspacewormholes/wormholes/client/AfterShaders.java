package dev.hyperspacewormholes.wormholes.client;

import com.mojang.blaze3d.shaders.FogShape;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import dev.hyperspacewormholes.wormholes.client.render.RenderStages;
import java.util.*;
import java.util.function.Consumer;
import net.minecraft.client.*;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.lwjgl.opengl.GL11;

// Shader packs change the colours of everything in the world, and some of ours have to be drawn on top once they're done
public final class AfterShaders {
    public interface Sky {
        void draw(Matrix4f view, Camera camera, float partialTick);
    }

    private static final List<Consumer<RenderLevelStageEvent>> DRAWS = new ArrayList<>();
    private static MultiBufferSource.BufferSource buffers;
    private static boolean viewIsSet;
    private static boolean drawingBehindWorld;
    private static Fog worldFog = new Fog(0, 0, new float[]{0, 0, 0, 1}, FogShape.SPHERE);

    private record Fog(float start, float end, float[] colour, FogShape shape) {
        static Fog getCurrent() {
            return new Fog(RenderSystem.getShaderFogStart(), RenderSystem.getShaderFogEnd(),
                    RenderSystem.getShaderFogColor().clone(), RenderSystem.getShaderFogShape());
        }

        void apply() {
            RenderSystem.setShaderFogStart(start);
            RenderSystem.setShaderFogEnd(end);
            RenderSystem.setShaderFogColor(colour[0], colour[1], colour[2], colour[3]);
            RenderSystem.setShaderFogShape(shape);
        }
    }

    public static void register(Consumer<RenderLevelStageEvent> draw) {
        if (DRAWS.isEmpty()) {
            RenderStages.afterEntities(event -> {
                if (ShaderPacks.isInUse()) worldFog = Fog.getCurrent();
            });
            RenderStages.finished(AfterShaders::drawAll);
        }
        DRAWS.add(draw);
    }

    public static void registerSky(ResourceKey<Level> dimension, Sky sky) {
        register(event -> {
            if (Minecraft.getInstance().level.dimension() != dimension) return;
            float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);
            drawBehindWorld(() -> sky.draw(event.getModelViewMatrix(), event.getCamera(), partialTick));
        });
    }

    private static void drawAll(RenderLevelStageEvent event) {
        if (!ShaderPacks.isInUse()) return;
        Fog before = Fog.getCurrent();
        Minecraft.getInstance().getMainRenderTarget().bindWrite(false);
        worldFog.apply();
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.defaultBlendFunc();
        try {
            drawInCameraView(event, () -> {
                viewIsSet = true;
                DRAWS.forEach(draw -> draw.accept(event));
            });
        } finally {
            viewIsSet = false;
            before.apply();
            RenderSystem.depthMask(true);
            RenderSystem.disableBlend();
            RenderSystem.defaultBlendFunc();
        }
    }

    public static MultiBufferSource.BufferSource getBuffers() {
        if (!viewIsSet) return Minecraft.getInstance().renderBuffers().bufferSource();
        if (buffers == null) buffers = MultiBufferSource.immediate(new ByteBufferBuilder(1 << 18));
        return buffers;
    }

    // The furthest depth only shows where there's sky
    public static void drawBehindWorld(Runnable draw) {
        Matrix4fStack modelView = RenderSystem.getModelViewStack();
        modelView.pushMatrix();
        modelView.identity();
        RenderSystem.applyModelViewMatrix();
        GL11.glDepthRange(1, 1);
        drawingBehindWorld = true;
        try {
            draw.run();
        } finally {
            drawingBehindWorld = false;
            GL11.glDepthRange(0, 1);
            RenderSystem.depthFunc(GL11.GL_LEQUAL);
            modelView.popMatrix();
            RenderSystem.applyModelViewMatrix();
        }
    }

    public static void setSkyDepthTest() {
        if (!drawingBehindWorld) {
            RenderSystem.disableDepthTest();
            return;
        }
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
    }

    public static void drawInCameraView(RenderLevelStageEvent event, Runnable draw) {
        if (viewIsSet) {
            draw.run();
            return;
        }
        Matrix4fStack modelView = RenderSystem.getModelViewStack();
        RenderSystem.backupProjectionMatrix();
        RenderSystem.setProjectionMatrix(new Matrix4f(event.getProjectionMatrix()), VertexSorting.DISTANCE_TO_ORIGIN);
        modelView.pushMatrix();
        modelView.set(event.getModelViewMatrix());
        RenderSystem.applyModelViewMatrix();
        try {
            draw.run();
        } finally {
            modelView.popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.restoreProjectionMatrix();
        }
    }
}
