package dev.hyperspacewormholes.hyperspace;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.IEventBus;
import org.slf4j.*;

public class Hyperspace {
    public static final String MOD_ID = "hyperspace_wormholes";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
    public static final ResourceKey<Level> HYPERSPACE = ResourceKey.create(Registries.DIMENSION, id("hyperspace"));

    public static void init(IEventBus modBus) {
        OtherPlayersLegendaries.register();
        Zones.register();
        ModItems.register(modBus);
        HoopaStars.register(modBus);
        ModSounds.register(modBus);
        LevelScaling.register();
        Trips.register();
        Portals.register();
        LostItems.register();
        HoopaSummon.register();
        HoopaEvent.register();
        Feeding.register();
        Distortions.register(modBus);
        MapDistortions.register();
        Spawns.register();
        HyperspaceCommand.register();
        HyperspaceBosses.register();
        FloatingBalls.register(modBus);
        QuickBattles.register();
        Tasks.register();
        DonutPowers.register();
        HyperspaceAdvancements.register(modBus);
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }

    public static boolean inHyperspace(Entity entity) {
        return entity.level().dimension().equals(HYPERSPACE);
    }
}
