package dev.hyperspacewormholes.wormholes.ride;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.cobblemon.mod.common.pokemon.Pokemon;
import java.util.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.*;

public final class StaticPokemon {
    public static boolean isStatic(Entity entity) {
        if (!(entity instanceof PokemonEntity pokemon) || pokemon.getOwnerUUID() != null) return false;
        if (!UltraDimensions.isUltra(pokemon.level())) return false;
        return pokemon.isNoAi() || pokemon.getEntityData().get(PokemonEntity.getASPECTS()).contains(PlantXurkitrees.STATUE);
    }

    public static int getTrackingRange(Entity entity) {
        MinecraftServer server = entity.getServer();
        if (server == null || !isStatic(entity) && !RuinGuzzlord.isRuinGuzzlord(entity)) return 0;
        return server.getPlayerList().getViewDistance() * 16;
    }

    static boolean isSpecies(PokemonEntity entity, String name) {
        return entity.getPokemon().getSpecies().getResourceIdentifier().getPath().equals(name);
    }

    public static void setYaw(PokemonEntity entity, float yaw) {
        entity.setYRot(yaw);
        entity.setYBodyRot(yaw);
        entity.setYHeadRot(yaw);
    }

    static void standAt(PokemonEntity entity, Vec3 pos, float yaw) {
        entity.moveTo(pos.x, pos.y, pos.z, yaw, 0f);
        setYaw(entity, yaw);
    }

    // Cobblemon turns new Pokemon back to their spawn direction if this isn't changed too
    static void setSpawnYaw(PokemonEntity entity, float yaw) {
        setYaw(entity, yaw);
        entity.getEntityData().set(PokemonEntity.getSPAWN_DIRECTION(), Mth.wrapDegrees(yaw));
    }

    static void swapAspects(PokemonEntity entity, Set<String> remove, Set<String> add) {
        swapAspects(entity.getPokemon(), remove, add);
        entity.getEntityData().set(PokemonEntity.getASPECTS(), entity.getPokemon().getAspects());
    }

    static void swapAspects(Pokemon pokemon, Set<String> remove, Set<String> add) {
        Set<String> forced = new HashSet<>(pokemon.getForcedAspects());
        forced.removeAll(remove);
        forced.addAll(add);
        if (forced.equals(pokemon.getForcedAspects())) return;
        pokemon.setForcedAspects(forced);
        pokemon.updateAspects();
    }

    // False while the entities there are still loading, or it would end up there twice
    static boolean needsScenery(ServerLevel level, int x, int z, int range, String tag) {
        long chunk = ChunkPos.asLong(x >> 4, z >> 4);
        if (!level.hasChunk(x >> 4, z >> 4) || !level.areEntitiesLoaded(chunk)) return false;
        AABB around = new AABB(x - range, level.getMinBuildHeight(), z - range,
                x + range + 1, level.getMaxBuildHeight(), z + range + 1);
        return level.getEntitiesOfClass(PokemonEntity.class, around, pokemon -> pokemon.getTags().contains(tag)).isEmpty();
    }

    static void spawnScenery(PokemonEntity entity, String tag, float yaw) {
        setSpawnYaw(entity, yaw);
        entity.setInvulnerable(true);
        entity.setPersistenceRequired();
        entity.getEntityData().set(PokemonEntity.getUNBATTLEABLE(), true);
        entity.getEntityData().set(PokemonEntity.getHIDE_LABEL(), true);
        entity.addTag(tag);
        entity.level().addFreshEntity(entity);
    }
}
