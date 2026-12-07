package dev.hyperspacewormholes.wormholes.trainers;

import dev.hyperspacewormholes.wormholes.Wormholes;
import net.fabricmc.loader.api.FabricLoader;

/**
 * Trainers in the Ultra worlds. They need Radical Cobblemon Trainers API (rctapi), an optional dependency that is never
 * bundled; without it this does nothing. The classes that use it (trainers.rct) are only loaded by name from here.
 */
public final class ZoneTrainers {
    private static final String RCT = "dev.hyperspacewormholes.wormholes.trainers.rct.RctZoneTrainers";

    private ZoneTrainers() {}

    public static void register() {
        if (!FabricLoader.getInstance().isModLoaded("rctapi")) return;
        try {
            Class.forName(RCT).getMethod("register").invoke(null);
        } catch (ReflectiveOperationException | LinkageError e) {
            Wormholes.LOGGER.error("Couldn't start the Ultra world trainers with Radical Cobblemon Trainers API", e);
        }
    }
}
