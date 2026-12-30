package dev.hyperspacewormholes.wormholes.ride;

import dev.hyperspacewormholes.wormholes.Wormholes;
import java.util.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.minecraft.Util;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

public final class UltraBeastWorlds {
    public static final List<ResourceKey<Level>> WORLDS = List.of(Wormholes.ULTRA_DEEP_SEA, Wormholes.ULTRA_JUNGLE,
            Wormholes.ULTRA_PLANT, Wormholes.ULTRA_DESERT, Wormholes.ULTRA_CRATER, Wormholes.ULTRA_MEGALOPOLIS,
            Wormholes.ULTRA_RUIN, Wormholes.ULTRA_FOREST);

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(UltraBeastWorlds::tick);
        // Radical Cobblemon Trainers shouldn't spawn in Ultra Space
        ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
            String mod = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).getNamespace();
            if (mod.equals("rctmod") && UltraDimensions.isUltra(level)) entity.discard();
        });
    }

    public static List<ResourceKey<Level>> getAll() {
        List<ResourceKey<Level>> worlds = new ArrayList<>(WORLDS);
        worlds.addAll(UltraWorlds.getDimensions());
        return worlds;
    }

    public static boolean isHome(Level level) {
        return isHome(level.dimension());
    }

    public static boolean isHome(ResourceKey<Level> world) {
        return WORLDS.contains(world) || UltraWorlds.has(world);
    }

    public static List<String> getBeasts(ResourceKey<Level> home) {
        if (!isHome(home)) return List.of();
        return UltraBeasts.getBeastsIn(home).stream().map(UltraBeasts.Beast::species)
                .filter(WormholePokemon::isImplemented).toList();
    }

    static @Nullable String pickBeast(ResourceKey<Level> world, RandomSource random) {
        List<String> beasts = getBeasts(world);
        if (beasts.isEmpty()) return null;
        return WormholePokemon.createUltraBeast(Util.getRandom(beasts, random), random);
    }

    private static void tick(MinecraftServer server) {
        CustomWormholes.tick(server);
        if (server.getTickCount() % 40 != 0) return;
        for (ResourceKey<Level> key : getAll()) {
            ServerLevel level = server.getLevel(key);
            if (level == null || level.players().isEmpty() || WaysHome.hasOpenUntilEmpty(level)) continue;
            ServerPlayer player = level.players().getFirst();
            if (!player.isAlive() || UltraWarpRide.isRiding(player)) continue;
            HomePoint home = player.getAttachedOrElse(Wormholes.ULTRA_HOME, HomePoint.worldSpawn(server));
            WormholeExits.openWayHomeBeside(player, home);
        }
    }
}
