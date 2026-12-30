package dev.hyperspacewormholes.hyperspace;

import dev.hyperspacewormholes.wormholes.client.WormholesClient;
import java.lang.reflect.Method;
import net.minecraft.client.Minecraft;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

public class IrisOff {
    private static Object config;
    private static Method areShadersEnabled;
    private static Method setShadersEnabled;
    private static boolean turnedOff;

    public static void register() {
        if (!ModList.get().isLoaded("iris")) return;
        try {
            Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            config = api.getMethod("getConfig").invoke(api.getMethod("getInstance").invoke(null));
            Class<?> configType = Class.forName("net.irisshaders.iris.api.v0.IrisApiConfig");
            areShadersEnabled = configType.getMethod("areShadersEnabled");
            setShadersEnabled = configType.getMethod("setShadersEnabledAndApply", boolean.class);
        } catch (Exception e) {
            Hyperspace.LOGGER.warn("Couldn't hook into Iris, shaders stay on in Hyperspace", e);
            return;
        }
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> tick(Minecraft.getInstance()));
        WormholesClient.onDisconnect(IrisOff::turnBackOn);
    }

    private static void turnBackOn() {
        if (config == null || !turnedOff) return;
        turnedOff = false;
        try {
            setShadersEnabled.invoke(config, true);
        } catch (Exception e) {
            Hyperspace.LOGGER.warn("Couldn't switch Iris shaders back on", e);
        }
    }

    private static void tick(Minecraft client) {
        if (config == null) return;
        try {
            if (!HyperspaceMusic.isInside()) {
                turnBackOn();
            } else if ((boolean) areShadersEnabled.invoke(config)) {
                setShadersEnabled.invoke(config, false);
                turnedOff = true;
            }
        } catch (Exception e) {
            Hyperspace.LOGGER.warn("Couldn't switch Iris shaders", e);
            config = null;
        }
    }
}
