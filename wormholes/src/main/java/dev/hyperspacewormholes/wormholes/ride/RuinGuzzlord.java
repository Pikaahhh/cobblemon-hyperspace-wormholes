package dev.hyperspacewormholes.wormholes.ride;

import com.cobblemon.mod.common.api.Priority;
import com.cobblemon.mod.common.api.events.CobblemonEvents;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.cobblemon.mod.common.pokemon.Pokemon;
import dev.hyperspacewormholes.wormholes.Wormholes;
import kotlin.Unit;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The Ultra Ruin's Guzzlord. It eats until you come close or a battle starts, then turns, roars and becomes an
 * ordinary wild Pokemon. It can't be caught before that. If it's saved halfway through the turn or roar, it
 * skips the rest.
 */
public final class RuinGuzzlord {
    private static final String EATING = "hyperspace_eating", TURNING = "hyperspace_turning", ROARING = "hyperspace_roaring";
    private static final Set<String> STAGES = Set.of(EATING, TURNING, ROARING);
    private static final String ROAR = "q.bedrock_primary('guzzlord_roar', 'roar', q.curve('symmetrical'))";
    private static final double WAKE = 15, HEIGHT = 6;
    private static final int TURN_TICKS = 26, STAND_TICK = 20, ROAR_TICK = 29, CRY_TICK = ROAR_TICK + 16;
    private static final int DONE_TICK = ROAR_TICK + 49;

    private static final class Meal {
        int age = -1;
        float from, turn;
    }

    private static final Map<PokemonEntity, Meal> MEALS = new HashMap<>();

    private RuinGuzzlord() {}

    public static void register() {
        CobblemonEvents.THROWN_POKEBALL_HIT.subscribe(Priority.HIGHEST, event -> {
            if (busy(event.getPokemon())) event.cancel();
            return Unit.INSTANCE;
        });
        CobblemonEvents.POKEMON_CAPTURED.subscribe(Priority.HIGHEST, event -> {
            stage(event.getPokemon(), null);
            return Unit.INSTANCE;
        });
        ServerEntityEvents.ENTITY_LOAD.register(RuinGuzzlord::onLoad);
        ServerTickEvents.END_SERVER_TICK.register(RuinGuzzlord::tick);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> MEALS.clear());
    }

    static boolean eats(Level level, PokemonEntity entity) {
        return level.dimension() == Wormholes.ULTRA_RUIN
                && entity.getPokemon().getSpecies().getResourceIdentifier().getPath().equals("guzzlord");
    }

    static void eat(PokemonEntity entity) {
        stage(entity, EATING);
    }

    static boolean met(Entity entity) {
        return entity instanceof PokemonEntity pokemon && eats(entity.level(), pokemon) && WormholeDestinations.held(entity);
    }

    public static boolean turns(PokemonEntity entity) {
        Set<String> aspects = entity.getEntityData().get(PokemonEntity.getASPECTS());
        return aspects.contains(TURNING) || aspects.contains(ROARING);
    }

    private static boolean busy(PokemonEntity entity) {
        return entity.getPokemon().getForcedAspects().stream().anyMatch(STAGES::contains);
    }

    private static void stage(PokemonEntity entity, @Nullable String stage) {
        stage(entity.getPokemon(), stage);
        entity.getEntityData().set(PokemonEntity.getASPECTS(), entity.getPokemon().getAspects());
    }

    private static void stage(Pokemon pokemon, @Nullable String stage) {
        Set<String> forced = new HashSet<>(pokemon.getForcedAspects());
        boolean changed = forced.removeAll(STAGES);
        if (stage != null) changed |= forced.add(stage);
        if (!changed) return;
        pokemon.setForcedAspects(forced);
        pokemon.updateAspects();
    }

    private static void onLoad(Entity entity, ServerLevel level) {
        if (!(entity instanceof PokemonEntity pokemon) || !eats(level, pokemon) || !busy(pokemon)) return;
        if (!pokemon.getPokemon().getForcedAspects().contains(EATING)) {
            calm(pokemon);
            return;
        }
        stage(pokemon, EATING);
        face(pokemon, pokemon.getYRot());
        MEALS.putIfAbsent(pokemon, new Meal());
    }

    private static void tick(MinecraftServer server) {
        for (Iterator<Map.Entry<PokemonEntity, Meal>> it = MEALS.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<PokemonEntity, Meal> m = it.next();
            PokemonEntity e = m.getKey();
            Meal meal = m.getValue();
            if (!e.isAlive() || !busy(e) || !(e.level() instanceof ServerLevel level)) {
                it.remove();
                continue;
            }
            Player player = OwnEncounters.nearest(e, level, e.position(), -1);
            if (meal.age < 0) {
                if (!near(e, player) && !e.isBattling() && e.hurtTime == 0) continue;
                meal.from = e.getYRot();
                stage(e, TURNING);
            }
            meal.age++;
            if (meal.age <= TURN_TICKS) turn(e, meal, player);
            if (meal.age == STAND_TICK) stage(e, ROARING);
            if (meal.age == ROAR_TICK) e.playAnimation(ROAR, List.of());
            if (meal.age == CRY_TICK) WormholeSounds.cry(e);
            if (meal.age < DONE_TICK) continue;
            calm(e);
            it.remove();
        }
    }

    private static boolean near(PokemonEntity entity, @Nullable Player player) {
        return player != null && Math.abs(player.getY() - entity.getY()) < HEIGHT
                && entity.getBoundingBox().distanceToSqr(player.position()) < WAKE * WAKE;
    }

    /** Keeps turning the same way, even if the player crosses behind it. */
    private static void turn(PokemonEntity entity, Meal meal, @Nullable Player player) {
        if (player != null) {
            meal.turn += Mth.wrapDegrees(WildsShadows.facing(entity.position(), player.position()) - meal.from - meal.turn);
        }
        float t = meal.age / (float) TURN_TICKS;
        face(entity, Mth.wrapDegrees(meal.from + meal.turn * t * t * (3 - 2 * t)));
    }

    private static void face(PokemonEntity entity, float yaw) {
        entity.setYRot(yaw);
        entity.setYBodyRot(yaw);
        entity.setYHeadRot(yaw);
        entity.getEntityData().set(PokemonEntity.getSPAWN_DIRECTION(), Mth.wrapDegrees(yaw));
    }

    private static void calm(PokemonEntity entity) {
        stage(entity, null);
        face(entity, entity.getYRot());
        entity.setNoAi(false);
    }
}
