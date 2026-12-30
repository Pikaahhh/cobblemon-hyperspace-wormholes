package dev.hyperspacewormholes.wormholes.ride;

import com.cobblemon.mod.common.api.Priority;
import com.cobblemon.mod.common.api.events.CobblemonEvents;
import dev.hyperspacewormholes.wormholes.NaturalLegendaries;
import kotlin.Unit;
import net.minecraft.world.level.Level;

public final class UltraWorldSpawns {
    static void register() {
        CobblemonEvents.POKEMON_ENTITY_SPAWN.subscribe(Priority.HIGHEST, event -> {
            if (NaturalLegendaries.isNatural(event) && isBlocked(event.getEntity().level())) event.cancel();
            return Unit.INSTANCE;
        });
    }

    public static boolean isBlocked(Level level) {
        if (!UltraZones.isZone(level)) return false;
        UltraWorlds.World world = UltraWorlds.get(level.dimension());
        return world == null || !world.spawning();
    }
}
