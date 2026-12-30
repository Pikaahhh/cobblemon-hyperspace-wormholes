package dev.hyperspacewormholes.hyperspace;

import net.fabricmc.api.ModInitializer;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import org.slf4j.*;

public class Hyperspace implements ModInitializer {
    public static final String MOD_ID = "hyperspace_wormholes";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
    public static final ResourceKey<Level> HYPERSPACE = ResourceKey.create(Registries.DIMENSION, id("hyperspace"));

    @Override
    public void onInitialize() {
        OtherPlayersLegendaries.register();
        Zones.register();
        ModItems.register();
        HoopaStars.register();
        ModSounds.register();
        LevelScaling.register();
        Trips.register();
        Portals.register();
        LostItems.register();
        HoopaSummon.register();
        HoopaEvent.register();
        Feeding.register();
        Distortions.register();
        MapDistortions.register();
        Spawns.register();
        HyperspaceCommand.register();
        HyperspaceBosses.register();
        FloatingBalls.register();
        QuickBattles.register();
        Tasks.register();
        DonutPowers.register();
        HyperspaceAdvancements.register();
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }

    public static boolean inHyperspace(Entity entity) {
        return entity.level().dimension().equals(HYPERSPACE);
    }
}
