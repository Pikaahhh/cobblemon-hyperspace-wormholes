package dev.hyperspacewormholes.wormholes.ride;

import dev.hyperspacewormholes.wormholes.Wormholes;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/** The Ultra Beasts' own worlds, and the way home kept open while anyone is in one. */
public final class UltraBeastWorlds {
    public static final List<ResourceKey<Level>> WORLDS = List.of(Wormholes.ULTRA_DEEP_SEA, Wormholes.ULTRA_JUNGLE,
            Wormholes.ULTRA_PLANT, Wormholes.ULTRA_DESERT, Wormholes.ULTRA_CRATER, Wormholes.ULTRA_MEGALOPOLIS,
            Wormholes.ULTRA_RUIN, Wormholes.ULTRA_FOREST);

    private UltraBeastWorlds() {}

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(UltraBeastWorlds::tick);
        ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
            if (UltraDimensions.isUltra(level)
                    && BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).getNamespace().equals("rctmod")) {
                entity.discard();
            }
        });
    }

    public static List<ResourceKey<Level>> all() {
        List<ResourceKey<Level>> worlds = new ArrayList<>(WORLDS);
        worlds.addAll(UltraWorlds.all());
        return worlds;
    }

    public static boolean isHome(Level level) {
        return isHome(level.dimension());
    }

    public static boolean isHome(ResourceKey<Level> world) {
        return WORLDS.contains(world) || UltraWorlds.has(world);
    }

    public static List<String> beastsOf(ResourceKey<Level> home) {
        if (!isHome(home)) return List.of();
        return UltraBeasts.livingIn(home).stream().map(UltraBeasts.Beast::species).filter(WormholePokemon::known).toList();
    }

    public static @Nullable ResourceKey<Level> homeOf(@Nullable String properties) {
        if (properties == null || !properties.startsWith("species=")) return null;
        String species = properties.substring("species=".length()).split(" ")[0];
        return UltraBeasts.homeOf(species);
    }

    private static void tick(MinecraftServer server) {
        if (server.getTickCount() % 40 != 0) return;
        for (ResourceKey<Level> key : all()) {
            ServerLevel level = server.getLevel(key);
            if (level == null || level.players().isEmpty() || WaysHome.hasOpenUntilEmpty(level)) continue;
            ServerPlayer player = level.players().getFirst();
            if (!player.isAlive() || UltraWarpRide.isRiding(player)) continue;
            HomePoint home = player.getAttached(Wormholes.ULTRA_HOME);
            WormholeDestinations.openWayHomeBeside(player, home != null ? home : HomePoint.worldSpawn(server));
        }
    }
}
