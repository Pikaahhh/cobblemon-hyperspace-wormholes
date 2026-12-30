package dev.hyperspacewormholes.wormholes.client;

import dev.hyperspacewormholes.wormholes.Wormholes;
import net.fabricmc.loader.api.FabricLoader;

final class JadeCompat {
    private static boolean hiddenByUs;
    private static boolean failed;

    static void hide() {
        if (!hiddenByUs) hiddenByUs = setShown(false);
    }

    static void restore() {
        if (hiddenByUs) setShown(true);
        hiddenByUs = false;
    }

    // Only true if we changed it. Some players hide the tooltip themselves
    private static boolean setShown(boolean shown) {
        if (failed || !FabricLoader.getInstance().isModLoaded("jade")) return false;
        try {
            Class<?> config = Class.forName("snownee.jade.api.config.IWailaConfig");
            Object general = config.getMethod("getGeneral").invoke(config.getMethod("get").invoke(null));
            boolean wasShown = (boolean) general.getClass().getMethod("shouldDisplayTooltip").invoke(general);
            if (!shown && !wasShown) return false;
            Class<?> generalType = Class.forName("snownee.jade.api.config.IWailaConfig$IConfigGeneral");
            generalType.getMethod("setDisplayTooltip", boolean.class).invoke(general, shown);
            return true;
        } catch (ReflectiveOperationException | RuntimeException e) {
            Wormholes.LOGGER.warn("Couldn't toggle Jade's tooltip for the ride", e);
            failed = true;
            return false;
        }
    }
}
