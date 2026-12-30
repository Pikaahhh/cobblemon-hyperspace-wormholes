package dev.hyperspacewormholes.wormholes.client;

import dev.hyperspacewormholes.wormholes.Wormholes;
import java.lang.reflect.Method;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;

public final class ShaderPacks {
    private static final String IRIS = "net.irisshaders.iris.";
    private static boolean lookedForIris;
    private static Object api;
    private static Method inUseMethod;
    private static Method shadowPassMethod;
    private static Method getManagerMethod;
    private static Method getPipelineMethod;
    private static Method getPhaseMethod;
    private static Method setPhaseMethod;
    private static Object nonePhase;

    private static boolean hasIris() {
        if (lookedForIris) return api != null;
        lookedForIris = true;
        try {
            Class<?> type = Class.forName(IRIS + "api.v0.IrisApi");
            inUseMethod = type.getMethod("isShaderPackInUse");
            shadowPassMethod = type.getMethod("isRenderingShadowPass");
            api = type.getMethod("getInstance").invoke(null);
        } catch (ReflectiveOperationException | LinkageError ignored) {
        }
        return api != null;
    }

    public static boolean isInUse() {
        return hasIris() && callIris(inUseMethod);
    }

    public static boolean isInShadowPass() {
        return isInUse() && callIris(shadowPassMethod);
    }

    private static boolean callIris(Method method) {
        try {
            return (boolean) method.invoke(api);
        } catch (ReflectiveOperationException e) {
            return false;
        }
    }

    // Shader packs replace the sky and Iris can't tell this is part of it
    public static void drawOutsideSky(Runnable draw) {
        Object pipeline = null;
        Object phase = null;
        if (isInUse()) {
            try {
                if (setPhaseMethod == null) findPhaseMethods();
                pipeline = getPipelineMethod.invoke(getManagerMethod.invoke(null));
                if (pipeline != null) {
                    phase = getPhaseMethod.invoke(pipeline);
                    setPhaseMethod.invoke(pipeline, nonePhase);
                }
            } catch (ReflectiveOperationException | LinkageError e) {
                pipeline = null;
            }
        }
        try {
            draw.run();
        } finally {
            try {
                if (pipeline != null && phase != null) setPhaseMethod.invoke(pipeline, phase);
            } catch (ReflectiveOperationException ignored) {
            }
        }
    }

    private static void findPhaseMethods() throws ReflectiveOperationException {
        Class<?> phases = Class.forName(IRIS + "pipeline.WorldRenderingPhase");
        Class<?> pipeline = Class.forName(IRIS + "pipeline.WorldRenderingPipeline");
        getManagerMethod = Class.forName(IRIS + "Iris").getMethod("getPipelineManager");
        getPipelineMethod = Class.forName(IRIS + "pipeline.PipelineManager").getMethod("getPipelineNullable");
        getPhaseMethod = pipeline.getMethod("getPhase");
        nonePhase = phases.getField("NONE").get(null);
        setPhaseMethod = pipeline.getMethod("setPhase", phases);
    }

    public static float getSkyScale() {
        return isInUse() ? 0.1f : 1f;
    }

    // The least night vision Iris gives a shader pack in our worlds, to keep them from going too dark
    public static float getAmbientLight() {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || !level.dimension().location().getNamespace().equals(Wormholes.MOD_ID)) return 0;
        float light = level.dimensionType().ambientLight();
        if (light >= 1) return 1;
        if (light > 0) return 0.35f;
        return 0.1f;
    }
}
