package dev.hyperspacewormholes.wormholes.ride;

import com.cobblemon.mod.common.api.pokemon.PokemonProperties;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import dev.hyperspacewormholes.wormholes.*;
import net.minecraft.core.*;
import net.minecraft.server.level.*;
import net.minecraft.world.phys.*;
import org.jetbrains.annotations.Nullable;

final class AnalyserPokemon {
    private static final int SPAWN_DISTANCE = 5;
    private static final int MAX_HEIGHT_DIFFERENCE = 4;
    private static final int[] EXTRA_DISTANCES = {0, 1, -1, 2, 3};
    private static final int[] SIDEWAYS = {0, 2, -2, 4, -4};

    static @Nullable PokemonEntity create(ServerLevel level, AnalyserData.MachineContents contents, ServerPlayer summoner) {
        String properties;
        if (contents.getRecipe() == AnalyserData.Recipe.COSMOG) {
            properties = "cosmog level=5 shiny=" + WormholeShinies.rollForAnalyser("cosmog", level.getRandom());
        } else {
            properties = WormholePokemon.pickRegularOfType(contents.getTypeName(), level.getRandom(), summoner);
        }
        if (properties == null) return null;

        PokemonEntity entity;
        try {
            entity = PokemonProperties.Companion.parse(properties).createEntity(level);
        } catch (RuntimeException e) {
            Wormholes.LOGGER.error("Couldn't make the Item Analyser's Pokémon '{}'", properties, e);
            return null;
        }
        if (PokemonEntry.parseProperties(properties).getScaleModifier() == null) {
            WormholePokemon.ensureAverageSize(entity.getPokemon());
        }
        entity.refreshDimensions();
        return entity;
    }

    static @Nullable Vec3 findLandingPos(ServerLevel level, BlockPos monitorPos, Direction behind, PokemonEntity entity) {
        BlockPos startPos = monitorPos.relative(behind, SPAWN_DISTANCE);
        float yaw = behind.getOpposite().toYRot();
        for (int extraDistance : EXTRA_DISTANCES) {
            for (int sideways : SIDEWAYS) {
                BlockPos checkPos = startPos.relative(behind, extraDistance).relative(behind.getClockWise(), sideways);
                Vec3 groundPos = LandingGround.findBelow(level, Vec3.atBottomCenterOf(checkPos.above(MAX_HEIGHT_DIFFERENCE)));
                if (Math.abs(groundPos.y - startPos.getY()) > MAX_HEIGHT_DIFFERENCE) continue;
                entity.moveTo(groundPos.x, groundPos.y, groundPos.z, yaw, 0f);
                AABB boundingBox = entity.getBoundingBox();
                if (level.getBlockCollisions(entity, boundingBox).iterator().hasNext()) continue;
                if (level.containsAnyLiquid(boundingBox)) continue;
                Vec3 portalPos = groundPos.add(0, entity.getBbHeight() + PokemonArrivals.PORTAL_GAP, 0);
                if (PokemonArrivals.isPortalClear(level, portalPos)) return groundPos;
            }
        }
        return null;
    }
}
