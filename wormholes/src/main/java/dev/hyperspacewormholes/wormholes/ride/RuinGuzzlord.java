package dev.hyperspacewormholes.wormholes.ride;

import com.cobblemon.mod.common.api.Priority;
import com.cobblemon.mod.common.api.events.CobblemonEvents;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import dev.hyperspacewormholes.wormholes.Wormholes;
import java.util.*;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

public final class RuinGuzzlord {
    private static final String EATING = "hyperspace_eating";
    private static final String TURNING = "hyperspace_turning";
    private static final String ROARING = "hyperspace_roaring";
    private static final Set<String> STAGE_ASPECTS = Set.of(EATING, TURNING, ROARING);
    private static final String ROAR_ANIMATION = "q.bedrock_primary('guzzlord_roar', 'roar', q.curve('symmetrical'))";
    private static final double WAKE_RANGE = 15;
    private static final double WAKE_HEIGHT = 6;
    private static final int TURN_TICKS = 26;
    private static final int STAND_TICK = 20;
    private static final int ROAR_TICK = 29;
    private static final int CRY_TICK = ROAR_TICK + 16;
    private static final int DONE_TICK = ROAR_TICK + 49;
    private static final Map<PokemonEntity, Meal> MEALS = new HashMap<>();

    private static final class Meal {
        int age = -1;
        float startYaw;
        float turnedYaw;
    }

    public static void register() {
        CobblemonEvents.THROWN_POKEBALL_HIT.subscribe(Priority.HIGHEST, event -> {
            if (isBusy(event.getPokemon())) event.cancel();
        });
        CobblemonEvents.POKEMON_CAPTURED.subscribe(Priority.HIGHEST, event -> {
            StaticPokemon.swapAspects(event.getPokemon(), STAGE_ASPECTS, Set.of());
        });
        Wormholes.onEntityLoad((entity, level) -> {
            if (!(entity instanceof PokemonEntity pokemon) || !shouldEat(pokemon) || !isBusy(pokemon)) return;
            if (pokemon.getPokemon().getForcedAspects().contains(EATING)) {
                startEating(pokemon);
                StaticPokemon.setSpawnYaw(pokemon, pokemon.getYRot());
                MEALS.putIfAbsent(pokemon, new Meal());
            } else {
                stopEating(pokemon);
            }
        });
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) ->
                MEALS.entrySet().removeIf(meal -> tickUntilDone(meal.getKey(), meal.getValue())));
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> MEALS.clear());
    }

    static boolean shouldEat(PokemonEntity entity) {
        return entity.level().dimension() == Wormholes.ULTRA_RUIN && StaticPokemon.isSpecies(entity, "guzzlord");
    }

    static void startEating(PokemonEntity entity) {
        setStage(entity, EATING);
    }

    private static void setStage(PokemonEntity entity, String stage) {
        StaticPokemon.swapAspects(entity, STAGE_ASPECTS, Set.of(stage));
    }

    static boolean isRuinGuzzlord(Entity entity) {
        return entity instanceof PokemonEntity pokemon && shouldEat(pokemon) && WormholeDestinations.staysPut(entity);
    }

    public static boolean isTurning(PokemonEntity entity) {
        Set<String> aspects = entity.getEntityData().get(PokemonEntity.getASPECTS());
        return aspects.contains(TURNING) || aspects.contains(ROARING);
    }

    private static boolean isBusy(PokemonEntity entity) {
        return !Collections.disjoint(entity.getPokemon().getForcedAspects(), STAGE_ASPECTS);
    }

    private static boolean tickUntilDone(PokemonEntity pokemon, Meal meal) {
        if (!pokemon.isAlive() || !isBusy(pokemon)) return true;
        Player player = OwnEncounters.getNearestPlayer(pokemon, pokemon.position(), -1);
        if (meal.age < 0) {
            boolean isNear = player != null && Math.abs(player.getY() - pokemon.getY()) < WAKE_HEIGHT
                    && pokemon.getBoundingBox().distanceToSqr(player.position()) < WAKE_RANGE * WAKE_RANGE;
            if (!isNear && !pokemon.isBattling() && pokemon.hurtTime == 0) return false;
            meal.startYaw = pokemon.getYRot();
            setStage(pokemon, TURNING);
        }

        meal.age++;
        if (meal.age <= TURN_TICKS) {
            if (player != null) {
                float yaw = WildsShadows.getYawTo(pokemon.position(), player.position());
                meal.turnedYaw = getTurnTowards(meal, yaw);
            }
            float progress = meal.age / (float) TURN_TICKS;
            float yaw = meal.startYaw + meal.turnedYaw * progress * progress * (3 - 2 * progress);
            StaticPokemon.setSpawnYaw(pokemon, Mth.wrapDegrees(yaw));
        }
        if (meal.age == STAND_TICK) setStage(pokemon, ROARING);
        if (meal.age == ROAR_TICK) pokemon.playAnimation(ROAR_ANIMATION, List.of());
        if (meal.age == CRY_TICK) WormholeSounds.playCry(pokemon);
        if (meal.age < DONE_TICK) return false;
        stopEating(pokemon);
        return true;
    }

    private static float getTurnTowards(Meal meal, float yaw) {
        return meal.turnedYaw + Mth.wrapDegrees(yaw - meal.startYaw - meal.turnedYaw);
    }

    private static void stopEating(PokemonEntity entity) {
        StaticPokemon.swapAspects(entity, STAGE_ASPECTS, Set.of());
        StaticPokemon.setSpawnYaw(entity, entity.getYRot());
        entity.setNoAi(false);
    }
}
