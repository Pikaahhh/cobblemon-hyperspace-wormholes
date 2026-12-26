package dev.hyperspacewormholes.wormholes.ride;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import dev.hyperspacewormholes.wormholes.Wormholes;
import dev.hyperspacewormholes.wormholes.boss.BossDef;
import dev.hyperspacewormholes.wormholes.boss.BossDefs;
import dev.hyperspacewormholes.wormholes.boss.Bosses;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Spawns the bosses in custom Ultra Beast worlds, and removes them once everyone leaves. */
final class UltraWorldBosses {
    private static final String TAG = "hyperspace_wormholes.world_boss";
    private static final Map<ResourceKey<Level>, Map<Spot, UUID>> SPAWNED = new HashMap<>();

    record Spot(ResourceLocation boss, Vec3 at, float facing) {}

    private UltraWorldBosses() {}

    static void tick(MinecraftServer server) {
        for (ResourceKey<Level> dimension : UltraWorlds.all()) {
            UltraWorlds.World world = UltraWorlds.get(dimension);
            ServerLevel level = server.getLevel(dimension);
            if (world == null || level == null) continue;
            List<Spot> spots = level.players().isEmpty() ? List.of() : world.bosses();
            Map<Spot, UUID> spawned = SPAWNED.get(dimension);
            if (spots.isEmpty() && spawned == null) continue;
            if (spawned == null) {
                spawned = new HashMap<>();
                SPAWNED.put(dimension, spawned);
            }
            spawned.entrySet().removeIf(entry -> {
                if (spots.contains(entry.getKey())) return false;
                Entity entity = level.getEntity(entry.getValue());
                if (entity != null) entity.discard();
                return true;
            });
            for (Spot spot : spots) {
                if (spawned.containsKey(spot) || !level.isPositionEntityTicking(BlockPos.containing(spot.at()))) continue;
                spawned.put(spot, spawn(level, spot));
            }
            if (spots.isEmpty()) SPAWNED.remove(dimension);
        }
    }

    private static UUID spawn(ServerLevel level, Spot spot) {
        BossDef def = BossDefs.get(spot.boss());
        PokemonEntity entity = def == null ? null : Bosses.spawn(level, def, spot.at(), spot.facing());
        if (entity == null) {
            Wormholes.LOGGER.warn("Couldn't spawn the boss {} in {}{}", spot.boss(), level.dimension().location(),
                    def == null ? ", as there's no boss file for it" : "");
            return Util.NIL_UUID;
        }
        entity.addTag(TAG);
        return entity.getUUID();
    }

    static void retry() {
        SPAWNED.values().forEach(spawned -> spawned.values().removeIf(Util.NIL_UUID::equals));
    }

    static void clear() {
        SPAWNED.clear();
    }

    static void onLoad(Entity entity, ServerLevel level) {
        if (entity instanceof PokemonEntity && entity.getTags().contains(TAG)
                && !SPAWNED.getOrDefault(level.dimension(), Map.of()).containsValue(entity.getUUID())) entity.discard();
    }
}
