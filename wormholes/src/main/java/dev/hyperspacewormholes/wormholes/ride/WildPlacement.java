package dev.hyperspacewormholes.wormholes.ride;

import com.cobblemon.mod.common.api.pokemon.PokemonProperties;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import dev.hyperspacewormholes.wormholes.PokemonEntry;
import dev.hyperspacewormholes.wormholes.ride.WormholeDestinations.*;
import dev.hyperspacewormholes.wormholes.world.Zone;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

public final class WildPlacement {
    private static final int[] AHEAD = {9, 7, 11, 5, 13};
    private static final int[] SIDE = {0, 3, -3, 6, -6};
    private static final int MAX_CLIMB = 24;
    private static final int WALK_SEARCH_RADIUS = 48;

    static void place(Arrival arrival, boolean rainbow, @Nullable Zone zone, boolean alpha, PokemonEntity entity) {
        ServerLevel level = arrival.level();
        boolean hasSpot = zone != null && zone.spot() != null;
        boolean isGiant = hasSpot && CraterGiants.shouldBeGiant(entity);
        if (alpha && !isGiant && WormholePokemon.canBeAlpha(level.getServer(), entity.getPokemon().getSpecies())) {
            entity.getPokemon().setAlpha(true);
        }
        if (isGiant) CraterGiants.makeCatchableGiant(entity);
        entity.refreshDimensions();
        entity.addTag(WormholeDestinations.STAYS_PUT);
        UltraStays.keep(level, entity);

        if (!hasSpot) {
            placeInOpenAir(entity, arrival);
            PokemonArrivals.start(entity, entity.position(), arrival.yaw() + 180f, arrival.plan().type(), rainbow);
        } else if (WormholeDestinations.isWilds(level.dimension())) {
            WildsShadows.hideInWilds(level, entity, zone, arrival.pos());
        } else if (ZoneLeaps.isLeapWorld(level)) {
            ZoneLeaps.hideAwayFrom(level, entity, zone, arrival.pos());
        } else {
            placeOnSpot(entity, zone, isGiant, arrival);
        }
    }

    private static void placeOnSpot(PokemonEntity entity, Zone zone, boolean isGiant, Arrival arrival) {
        ServerLevel level = arrival.level();
        Vec3 pos = zone.getStandingPos(zone.spot());
        Vec3 lookAt = arrival.pos();
        if (isGiant) {
            pos = CraterGiants.findFloor(level, pos);
            lookAt = findClosestWalkable(zone, pos, arrival.pos());
        }
        float yaw = UltraWorlds.getBeastFacing(level, WildsShadows.getYawTo(pos, lookAt));
        if (RuinGuzzlord.shouldEat(entity)) yaw += 180f;

        entity.moveTo(pos.x, pos.y, pos.z, yaw, 0f);
        StaticPokemon.setSpawnYaw(entity, yaw);
        entity.setNoAi(true);
        if (UltraPlantLightning.isUltraPlant(level)) PlantXurkitrees.putToSleep(entity);
        if (RuinGuzzlord.shouldEat(entity)) RuinGuzzlord.startEating(entity);
        level.addFreshEntity(entity);
    }

    public static void spawnOnSpot(WorldGenLevel level, Zone zone, List<PokemonEntry> pokemon) {
        String properties = WormholePokemon.pickFrom(pokemon, 0, level.getRandom(), null);
        if (properties == null) return;
        PokemonEntity entity = PokemonProperties.Companion.parse(properties).createEntity(level.getLevel());
        Vec3 pos = findTopOfSpot(level, zone);
        float yaw = WildsShadows.getYawTo(pos, Vec3.atBottomCenterOf(zone.arrival()));
        entity.moveTo(pos.x, pos.y, pos.z, yaw, 0f);
        StaticPokemon.setSpawnYaw(entity, yaw);
        entity.setNoAi(true);
        entity.setPersistenceRequired();
        level.addFreshEntity(entity);
    }

    // The ground can end up higher than the map itself
    private static Vec3 findTopOfSpot(WorldGenLevel level, Zone zone) {
        Vec3 pos = zone.getStandingPos(zone.spot());
        while (isInsideBlock(level, BlockPos.containing(pos))) pos = pos.add(0, 1, 0);
        return pos;
    }

    private static boolean isInsideBlock(WorldGenLevel level, BlockPos pos) {
        return level.getBlockState(pos).isSuffocating(level, pos);
    }

    private static Vec3 findClosestWalkable(Zone zone, Vec3 spot, Vec3 fallback) {
        Vec3 best = fallback;
        double bestDistance = Double.MAX_VALUE;
        for (int dx = -WALK_SEARCH_RADIUS; dx <= WALK_SEARCH_RADIUS; dx++) {
            for (int dz = -WALK_SEARCH_RADIUS; dz <= WALK_SEARCH_RADIUS; dz++) {
                double distance = dx * dx + dz * dz;
                if (distance >= bestDistance) continue;
                Vec3 pos = new Vec3(Math.floor(spot.x) + dx + 0.5, spot.y, Math.floor(spot.z) + dz + 0.5);
                if (!zone.isAllowedAt(pos.x, Math.min(spot.y, zone.ceiling()), pos.z)) continue;
                best = pos;
                bestDistance = distance;
            }
        }
        return best;
    }

    private static void placeInOpenAir(PokemonEntity entity, Arrival arrival) {
        ServerLevel level = arrival.level();
        Plan plan = arrival.plan();
        float yaw = arrival.yaw() + 180f;
        for (int ahead : AHEAD) {
            for (int side : SIDE) {
                BlockPos ground = LandingGround.findNear(level, plan.offset(BlockPos.containing(arrival.pos()), ahead, side));
                if (ground == null) continue;
                entity.moveTo(ground, yaw, 0f);
                if (!level.noCollision(entity)) continue;
                if (UltraWarpRules.isUnderwater(level) || !level.containsAnyLiquid(entity.getBoundingBox())) return;
            }
        }

        Vec3 ahead = arrival.pos().relative(plan.dir(), AHEAD[0]);
        Vec3 pos = LandingGround.findBelow(level, ahead);
        if (pos == ahead || arrival.pos().y - pos.y > LandingGround.MAX_HEIGHT_GAP) {
            pos = arrival.pos().relative(plan.dir().getClockWise(), 3);
            if (LandingGround.findBelow(level, pos) == pos) pos = arrival.pos();
        }
        entity.moveTo(pos.x, pos.y, pos.z, yaw, 0f);
        for (int up = 1; up <= MAX_CLIMB && !level.noCollision(entity); up++) {
            entity.moveTo(pos.x, pos.y + up, pos.z, yaw, 0f);
        }
    }
}
