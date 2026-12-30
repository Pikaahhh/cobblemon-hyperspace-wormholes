package dev.hyperspacewormholes.wormholes.ride;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import dev.hyperspacewormholes.wormholes.Wormholes;
import dev.hyperspacewormholes.wormholes.boss.*;
import java.util.*;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

final class UltraWorldBosses {
    private static final String TAG = "hyperspace_wormholes.world_boss";
    // One that couldn't spawn gets the nil UUID, or it would try again every tick
    private static final Map<ResourceKey<Level>, Map<BossSpot, UUID>> SPAWNED = new HashMap<>();

    record BossSpot(ResourceLocation boss, Vec3 pos, float facing) {}

    static void tick(MinecraftServer server) {
        for (ResourceKey<Level> dimension : UltraWorlds.getDimensions()) {
            UltraWorlds.World world = UltraWorlds.get(dimension);
            ServerLevel level = server.getLevel(dimension);
            if (world == null || level == null) continue;
            List<BossSpot> spots = level.players().isEmpty() ? List.of() : world.bosses();
            Map<BossSpot, UUID> spawned = SPAWNED.computeIfAbsent(dimension, key -> new HashMap<>());
            spawned.entrySet().removeIf(entry -> {
                if (spots.contains(entry.getKey())) return false;
                Entity entity = level.getEntity(entry.getValue());
                if (entity != null) entity.discard();
                return true;
            });
            for (BossSpot spot : spots) {
                if (spawned.containsKey(spot) || !level.isPositionEntityTicking(BlockPos.containing(spot.pos()))) continue;
                spawned.put(spot, spawnBoss(level, spot));
            }
        }
    }

    private static UUID spawnBoss(ServerLevel level, BossSpot spot) {
        BossDef def = BossDefs.get(spot.boss());
        PokemonEntity entity = null;
        if (def != null) entity = Bosses.spawn(level, def, spot.pos(), spot.facing());
        if (entity == null) {
            String reason = def == null ? ", as there's no boss file for it" : "";
            Wormholes.LOGGER.warn("Couldn't spawn the boss {} in {}{}", spot.boss(), level.dimension().location(), reason);
            return Util.NIL_UUID;
        }
        entity.addTag(TAG);
        return entity.getUUID();
    }

    static void retryFailed() {
        for (Map<BossSpot, UUID> spawned : SPAWNED.values()) spawned.values().removeIf(Util.NIL_UUID::equals);
    }

    static void clear() {
        SPAWNED.clear();
    }

    static void onLoad(Entity entity, ServerLevel level) {
        if (!(entity instanceof PokemonEntity) || !entity.getTags().contains(TAG)) return;
        Map<BossSpot, UUID> spawned = SPAWNED.getOrDefault(level.dimension(), Map.of());
        if (!spawned.containsValue(entity.getUUID())) entity.discard();
    }
}
