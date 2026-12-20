package dev.hyperspacewormholes.wormholes.client;

import com.mojang.blaze3d.shaders.FogShape;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.VertexSorting;
import dev.hyperspacewormholes.wormholes.Wormholes;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.lwjgl.opengl.GL11;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Checks if an Iris shaderpack is on (through Iris's API with reflection) and draws stuff in the world camera's view
 * after the world's done rendering.
 * While the world is drawn under a pack, Iris masks out core shaders it doesn't know (ours) and swaps vanilla's for the
 * pack's, and the pack can change the blending or throw away skies and clouds. So our effects are drawn with onFinished
 * instead, after the pack's last pass, where they look the same as without one. The main depth buffer still holds the
 * world then, so blocks and entities in front cover them.
 */
public final class ShaderPacks {
    /** The night vision for our dimensions that have some ambient light, and for those that have none. */
    private static final float AMBIENT = 0.35f, NO_AMBIENT = 0.1f;

    private static Object api;
    private static Method inUse, shadowPass, manager, pipelineOf, getPhase, setPhase;
    private static Object none;
    private static boolean looked;

    private static final List<Consumer<WorldRenderContext>> FINISHED = new ArrayList<>();
    private static MultiBufferSource.BufferSource finishedBuffers;
    private static boolean finishing, behind;
    private static Fog worldFog = new Fog(0, 0, new float[]{0, 0, 0, 1}, FogShape.SPHERE);

    private record Fog(float start, float end, float[] colour, FogShape shape) {
        static Fog current() {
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

    private ShaderPacks() {}

    /** True while Iris draws its shadow pass (the world from the sun), when an entity renderer is called a second time. */
    public static boolean inShadowPass() {
        if (!inUse()) return false;
        try {
            return (boolean) shadowPass.invoke(api);
        } catch (ReflectiveOperationException e) {
            return false;
        }
    }

    /**
     * Runs a sky draw as if it weren't in the sky: Iris gives textured sky draws the pack's sky program, and under a pack
     * like BSL the warp ride's nebula and the Megalopolis planets came out dark. Outside the sky phase they get its plain
     * textured program. Through Iris's internals with reflection; if they change, the draw just runs as is.
     * Draw the sky shrunk by skyScale() in there too, or the pack fogs it over as if it were far away.
     */
    public static void outsideSky(Runnable draw) {
        Object pipeline = null, phase = null;
        if (inUse()) {
            try {
                if (setPhase == null) {
                    Class<?> phases = Class.forName("net.irisshaders.iris.pipeline.WorldRenderingPhase");
                    Class<?> type = Class.forName("net.irisshaders.iris.pipeline.WorldRenderingPipeline");
                    manager = Class.forName("net.irisshaders.iris.Iris").getMethod("getPipelineManager");
                    pipelineOf = Class.forName("net.irisshaders.iris.pipeline.PipelineManager").getMethod("getPipelineNullable");
                    getPhase = type.getMethod("getPhase");
                    none = phases.getField("NONE").get(null);
                    setPhase = type.getMethod("setPhase", phases);
                }
                pipeline = pipelineOf.invoke(manager.invoke(null));
                if (pipeline != null) {
                    phase = getPhase.invoke(pipeline);
                    setPhase.invoke(pipeline, none);
                }
            } catch (ReflectiveOperationException | LinkageError e) {
                pipeline = null;
            }
        }
        try {
            draw.run();
        } finally {
            if (pipeline != null && phase != null) {
                try {
                    setPhase.invoke(pipeline, phase);
                } catch (ReflectiveOperationException ignored) {
                }
            }
        }
    }

    /** What to shrink a sky drawn in outsideSky by: it looks the same from the camera, but the pack's fog sees it close by. */
    public static float skyScale() {
        return inUse() ? 0.1f : 1f;
    }

    /**
     * How strong a night vision packs are told the player has in our dimensions, 0 to 1. Packs ignore a dimension's ambient
     * light, which leaves the Ultra Forest nearly black under most of them.
     */
    public static float ambient() {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || !level.dimension().location().getNamespace().equals(Wormholes.MOD_ID)) return 0;
        float light = level.dimensionType().ambientLight();
        if (light >= 1) return 1;
        return light > 0 ? AMBIENT : NO_AMBIENT;
    }

    public static boolean inUse() {
        if (!looked) {
            looked = true;
            try {
                Class<?> type = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
                api = type.getMethod("getInstance").invoke(null);
                inUse = type.getMethod("isShaderPackInUse");
                shadowPass = type.getMethod("isRenderingShadowPass");
            } catch (ReflectiveOperationException | LinkageError e) {
                api = null;
            }
        }
        if (api == null) return false;
        try {
            return (boolean) inUse.invoke(api);
        } catch (ReflectiveOperationException e) {
            return false;
        }
    }

    /**
     * Adds something to draw after the pack's last pass, in the camera's view and with the world's fog, in the order added.
     * It's never called without a pack. Draw with buffers(), as Iris holds back the world's own.
     */
    public static void onFinished(Consumer<WorldRenderContext> draw) {
        if (FINISHED.isEmpty()) {
            WorldRenderEvents.AFTER_ENTITIES.register(context -> keepFog());
            WorldRenderEvents.END.register(ShaderPacks::finish);
        }
        FINISHED.add(draw);
    }

    /** onFinished for a dimension's sky, drawn behind everything in the world. */
    public static void onFinishedSky(ResourceKey<Level> dimension, Consumer<WorldRenderContext> sky) {
        onFinished(context -> {
            if (context.world().dimension() == dimension) behindWorld(() -> sky.accept(context));
        });
    }

    private static void keepFog() {
        if (inUse()) worldFog = Fog.current();
    }

    private static void finish(WorldRenderContext context) {
        if (!inUse()) return;
        Fog before = Fog.current();
        Minecraft.getInstance().getMainRenderTarget().bindWrite(false);
        worldFog.apply();
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.defaultBlendFunc();
        try {
            inCameraView(context, () -> {
                finishing = true;
                try {
                    for (Consumer<WorldRenderContext> draw : FINISHED) draw.accept(context);
                } finally {
                    finishing = false;
                }
            });
        } finally {
            before.apply();
            RenderSystem.depthMask(true);
            RenderSystem.disableBlend();
            RenderSystem.defaultBlendFunc();
        }
    }

    /** The buffers to draw with: the world's, or our own in onFinished. */
    public static MultiBufferSource.BufferSource buffers() {
        if (!finishing) return Minecraft.getInstance().renderBuffers().bufferSource();
        if (finishedBuffers == null) finishedBuffers = MultiBufferSource.immediate(new ByteBufferBuilder(1 << 18));
        return finishedBuffers;
    }

    /** Draws a sky at the very back of the world (depth range 1) with no model view, so it only shows where nothing is in front. */
    public static void behindWorld(Runnable draw) {
        Matrix4fStack modelView = RenderSystem.getModelViewStack();
        modelView.pushMatrix();
        modelView.identity();
        RenderSystem.applyModelViewMatrix();
        GL11.glDepthRange(1, 1);
        behind = true;
        try {
            draw.run();
        } finally {
            behind = false;
            GL11.glDepthRange(0, 1);
            RenderSystem.depthFunc(GL11.GL_LEQUAL);
            modelView.popMatrix();
            RenderSystem.applyModelViewMatrix();
        }
    }

    /** The depth test for a sky. It's drawn first and doesn't need one, except in behindWorld. */
    public static void skyDepthTest() {
        if (behind) {
            RenderSystem.enableDepthTest();
            RenderSystem.depthFunc(GL11.GL_LEQUAL);
        } else {
            RenderSystem.disableDepthTest();
        }
    }

    public static void inCameraView(WorldRenderContext context, Runnable draw) {
        if (finishing) {
            draw.run();
            return;
        }
        Matrix4fStack modelView = RenderSystem.getModelViewStack();
        RenderSystem.backupProjectionMatrix();
        RenderSystem.setProjectionMatrix(new Matrix4f(context.projectionMatrix()), VertexSorting.DISTANCE_TO_ORIGIN);
        modelView.pushMatrix();
        modelView.set(context.positionMatrix());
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
