package dev.hyperspacewormholes.wormholes.trainers;

import dev.hyperspacewormholes.wormholes.Wormholes;
import net.neoforged.fml.ModList;

/** Starts the Ultra world trainers when Radical Cobblemon Trainers API is installed. */
public final class ZoneTrainers {
    private static final String RCT = "dev.hyperspacewormholes.wormholes.trainers.rct.RctZoneTrainers";

    private ZoneTrainers() {}

    public static void register() {
        if (!ModList.get().isLoaded("rctapi")) return;
        try {
            Class.forName(RCT).getMethod("register").invoke(null);
        } catch (ReflectiveOperationException | LinkageError e) {
            Wormholes.LOGGER.error("Couldn't start the Ultra world trainers with Radical Cobblemon Trainers API", e);
        }
    }
}
