package dev.hyperspacewormholes.wormholes.ride;

import com.cobblemon.mod.common.api.Priority;
import com.cobblemon.mod.common.api.entity.Despawner;
import com.cobblemon.mod.common.api.events.CobblemonEvents;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import dev.hyperspacewormholes.wormholes.Wormholes;
import dev.hyperspacewormholes.wormholes.world.*;
import java.util.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.util.*;
import net.minecraft.world.entity.*;

public final class PlantXurkitrees {
    public static final String STATUE = "hyperspace_statue";
    private static final String OLD_SCENERY_TAG = "hyperspace_wormholes.plant_statue";
    private static final String WAKE_TAG = "hyperspace_wormholes.plant_wake";
    private static final String HOLD_YAW_TAG = "hyperspace_wormholes.plant_hold";
    private static final int CHECK_INTERVAL_TICKS = 40;
    private static final int BOLT_TICKS = 3;
    private static final double WAKE_RANGE = 7;

    private static final Map<PokemonEntity, Integer> SLEEPING = new HashMap<>();
    private static final Map<PokemonEntity, Float> HELD_YAWS = new HashMap<>();
    static final Despawner<PokemonEntity> NEVER_DESPAWN = new Despawner<>() {
        @Override
        public void beginTracking(PokemonEntity entity) {}

        @Override
        public boolean shouldDespawn(PokemonEntity entity) {
            return false;
        }
    };

    public static void register() {
        CobblemonEvents.THROWN_POKEBALL_HIT.subscribe(Priority.HIGHEST, event -> {
            Set<String> tags = event.getPokemon().getTags();
            if (tags.contains(PlantStatues.SCENERY_TAG) || tags.contains(WAKE_TAG)) event.cancel();
        });
        ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
            if (entity instanceof PokemonEntity pokemon) onLoad(pokemon);
        });
        ServerTickEvents.END_SERVER_TICK.register(PlantXurkitrees::tick);
        ServerEntityEvents.ENTITY_UNLOAD.register((entity, level) -> HELD_YAWS.remove(entity));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            PlantStatues.clearCache();
            SLEEPING.clear();
            HELD_YAWS.clear();
        });
    }

    static void putToSleep(PokemonEntity entity) {
        StaticPokemon.swapAspects(entity, Set.of(), Set.of(STATUE));
        entity.addTag(WAKE_TAG);
        entity.addTag(HOLD_YAW_TAG);
    }

    private static void onLoad(PokemonEntity pokemon) {
        Set<String> tags = pokemon.getTags();
        if (tags.contains(OLD_SCENERY_TAG)) {
            pokemon.discard();
            return;
        }
        if (tags.contains(WAKE_TAG)) SLEEPING.putIfAbsent(pokemon, 0);
        if (!tags.contains(PlantStatues.SCENERY_TAG) && !tags.contains(HOLD_YAW_TAG)) return;
        pokemon.setDespawner(NEVER_DESPAWN);
        float yaw = Mth.wrapDegrees(pokemon.getYRot());
        pokemon.getEntityData().set(PokemonEntity.getSPAWN_DIRECTION(), yaw);
        HELD_YAWS.put(pokemon, yaw);
    }

    private static void tick(MinecraftServer server) {
        ServerLevel level = server.getLevel(Wormholes.ULTRA_PLANT);
        if (level == null) return;
        SLEEPING.entrySet().removeIf(sleeping -> tickSleeping(level, sleeping));
        HELD_YAWS.keySet().removeIf(Entity::isRemoved);
        HELD_YAWS.forEach((pokemon, yaw) -> {
            pokemon.setXRot(0);
            StaticPokemon.setYaw(pokemon, yaw);
        });
        if (server.getTickCount() % CHECK_INTERVAL_TICKS != 0 || level.players().isEmpty()) return;
        PlantStatues.spawnMissing(server, level);
    }

    private static boolean tickSleeping(ServerLevel level, Map.Entry<PokemonEntity, Integer> sleeping) {
        PokemonEntity pokemon = sleeping.getKey();
        if (pokemon.isRemoved() || pokemon.level() != level) return true;
        if (sleeping.getValue() == 0) {
            if (OwnEncounters.getNearestPlayer(pokemon, pokemon.position(), WAKE_RANGE) == null) return false;
            LightningBolt bolt = UltraPlantLightning.createBolt(level, pokemon.position());
            OwnEncounters.copyOwner(bolt, pokemon);
            level.addFreshEntity(bolt);
        }
        sleeping.setValue(sleeping.getValue() + 1);
        if (sleeping.getValue() < BOLT_TICKS) return false;
        StaticPokemon.swapAspects(pokemon, Set.of(STATUE), Set.of());
        pokemon.removeTag(WAKE_TAG);
        WormholeSounds.playCry(pokemon);
        return true;
    }
}
