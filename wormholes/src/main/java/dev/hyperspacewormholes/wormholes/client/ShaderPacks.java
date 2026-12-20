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
 * Checks for an Iris shader pack and draws our effects after it. During the world Iris masks out core shaders it
 * doesn't know, and packs can drop skies and clouds. After the pack's last pass they look the same as without
 * one, and the depth buffer still holds the world.
 */
public final class ShaderPacks {
    /** With some ambient light, and with none. */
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

    /** Iris calls entity renderers a second time for shadows. */
    public static boolean inShadowPass() {
        if (!inUse()) return false;
        try {
            return (boolean) shadowPass.invoke(api);
        } catch (ReflectiveOperationException e) {
            return false;
        }
    }

    /**
     * Iris draws textured skies with the pack's own sky program, which makes the ride's nebula and the
     * Megalopolis planets dark under BSL. This goes through Iris's internals by reflection, and draws as normal
     * if they change. Shrink the sky by skyScale() too, or the pack fogs it over.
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

    /** It looks the same from the camera, but the pack's fog thinks it's close by. */
    public static float skyScale() {
        return inUse() ? 0.1f : 1f;
    }

    /**
     * The night vision level packs are told the player has. They ignore a dimension's ambient light, which
     * leaves the Ultra Forest nearly black under most of them.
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
     * Draws something after the pack's last pass, in the order added. Never called without a pack. Use
     * buffers(), as Iris holds back the world's own.
     */
    public static void onFinished(Consumer<WorldRenderContext> draw) {
        if (FINISHED.isEmpty()) {
            WorldRenderEvents.AFTER_ENTITIES.register(context -> keepFog());
            WorldRenderEvents.END.register(ShaderPacks::finish);
        }
        FINISHED.add(draw);
    }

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

    /** The world's, or our own in onFinished. */
    public static MultiBufferSource.BufferSource buffers() {
        if (!finishing) return Minecraft.getInstance().renderBuffers().bufferSource();
        if (finishedBuffers == null) finishedBuffers = MultiBufferSource.immediate(new ByteBufferBuilder(1 << 18));
        return finishedBuffers;
    }

    /** At depth range 1 without a model view, so it only shows where nothing is in front. */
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

    /** A sky is drawn first and doesn't need one, except in behindWorld. */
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
