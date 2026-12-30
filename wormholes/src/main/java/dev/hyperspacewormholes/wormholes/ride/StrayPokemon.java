package dev.hyperspacewormholes.wormholes.ride;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import java.util.*;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.entity.EntityTypeTest;

public final class StrayPokemon {
    private static final double MOUNT_RANGE = 64;
    private static final List<PokemonEntity> TEMPORARY_MOUNTS = new ArrayList<>();

    public static void onEntityLoad(Entity entity) {
        if (entity instanceof PokemonEntity pokemon && pokemon.getTags().contains(Mounts.TEMPORARY_TAG)) TEMPORARY_MOUNTS.add(pokemon);
    }

    static void removeTemporaryMounts(Collection<RideSession> sessions) {
        for (PokemonEntity entity : List.copyOf(TEMPORARY_MOUNTS)) {
            UUID id = entity.getPokemon().getUuid();
            boolean inUse = sessions.stream()
                    .anyMatch(session -> session.mount != null && session.mount.getUuid().equals(id));
            if (entity.isRemoved() || inUse && UltraWarpRules.inWarp(entity)) continue;
            Mounts.dismountAll(entity);
            entity.discard();
        }
        TEMPORARY_MOUNTS.clear();
    }

    static void removeFromWarp(ServerLevel warp, Map<UUID, RideSession> sessions) {
        Set<Entity> mounts = new HashSet<>();
        sessions.forEach((id, session) -> {
            ServerPlayer rider = warp.getServer().getPlayerList().getPlayer(id);
            if (rider.getVehicle() instanceof PokemonEntity ridden && !ridden.isRemoved()) {
                mounts.add(ridden);
            } else if (session.mount != null) {
                warp.getEntitiesOfClass(PokemonEntity.class, rider.getBoundingBox().inflate(MOUNT_RANGE),
                                pokemon -> pokemon.getPokemon().getUuid().equals(session.mount.getUuid())).stream()
                        .min(Comparator.comparingDouble(pokemon -> pokemon.distanceToSqr(rider))).ifPresent(mounts::add);
            }
        });
        warp.getEntities(EntityTypeTest.forClass(PokemonEntity.class), pokemon -> !mounts.contains(pokemon)).forEach(Entity::discard);
    }
}
