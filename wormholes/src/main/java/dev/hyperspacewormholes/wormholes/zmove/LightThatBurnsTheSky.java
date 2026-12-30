package dev.hyperspacewormholes.wormholes.zmove;

import com.cobblemon.mod.common.api.Priority;
import com.cobblemon.mod.common.api.battles.model.PokemonBattle;
import com.cobblemon.mod.common.api.battles.model.actor.*;
import com.cobblemon.mod.common.api.events.CobblemonEvents;
import com.cobblemon.mod.common.api.moves.animations.*;
import com.cobblemon.mod.common.api.moves.animations.keyframes.ActionEffectKeyframe;
import com.cobblemon.mod.common.battles.BattleSide;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import dev.hyperspacewormholes.usum.MoveFx;
import dev.hyperspacewormholes.wormholes.Wormholes;
import dev.hyperspacewormholes.wormholes.boss.*;
import dev.hyperspacewormholes.wormholes.network.*;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import kotlin.Unit;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import static dev.hyperspacewormholes.wormholes.zmove.BurnsSkyTimeline.*;

public final class LightThatBurnsTheSky implements ActionEffectKeyframe {
    private static final int Z_POWER_TICKS = 160;
    private static final double HEAD_HEIGHT = 0.79;
    private static final double MOUTH_REACH = 0.35;

    record Cue(int at, String sound, float pitch) {}

    static final List<Cue> SOUNDS = List.of(cue(115, "c03c6"), cue(158, "c03c7.a5a3b938"), cue(243, "c03c8"),
            cue(277, "c03c9.a85156a2"), cue(372, "c03ca.338ac08b"), cue(443, "c03c9.997b96e5"), cue(454, "c03cc"),
            cue(454, "c03cb.0e9bd64e"), cue(494, "c03cd"), cue(498, "c03ce.6745c9d0"), cue(528, "c03cf"), cue(567, "c03d0"),
            cue(581, "c03d1"), cue(640, "c03a5"), cue(666, "c03d2"), cue(690, "c03d3"), cue(693, "c03d4"), cue(722, "c03d5"),
            cue(724, "c039a"), new Cue(at(751), "c03b2.87b80dc9", 1.2756f), cue(754, "c039b"), cue(785, "c039f"), cue(807, "c03d6"),
            cue(837, "c0396"), cue(850, "c03d7"), cue(863, "c039c"));
    private static final List<BurnsSkyMove> ACTIVE_MOVES = new ArrayList<>();
    private static final Map<UUID, Long> Z_POWER_TIMES = new HashMap<>();

    private static Cue cue(float frame, String sound) {
        return new Cue(at(frame), sound, 1);
    }

    public static void register() {
        ActionEffectKeyframe.Companion.getTypes().put("hyperspace_wormholes:light_that_burns_the_sky", LightThatBurnsTheSky.class);
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> ACTIVE_MOVES.removeIf(BurnsSkyMove::tick));
        CobblemonEvents.ZPOWER_USED.subscribe(Priority.LOWEST, event -> {
            PokemonEntity entity = event.getPokemon().getEffectedPokemon().getEntity();
            if (entity == null) return Unit.INSTANCE;
            Z_POWER_TIMES.put(entity.getUUID(), entity.level().getGameTime());
            for (BurnsSkyMove move : ACTIVE_MOVES) {
                if (move.user == entity && move.age < 0) move.age = Math.min(move.age, -Z_POWER_TICKS);
            }
            return Unit.INSTANCE;
        });
        NeoForge.EVENT_BUS.addListener((ServerStoppingEvent event) -> {
            for (BurnsSkyMove move : ACTIVE_MOVES) {
                move.finish();
                move.future.complete(Unit.INSTANCE);
            }
            ACTIVE_MOVES.clear();
            Z_POWER_TIMES.clear();
        });
    }

    @Override
    public CompletableFuture<Unit> play(ActionEffectContext context) {
        List<Entity> users = MoveFx.getEntities(context, UsersProvider.class);
        if (users.isEmpty() || !(users.getFirst() instanceof PokemonEntity user) || !(user.level() instanceof ServerLevel level)) {
            return CompletableFuture.completedFuture(Unit.INSTANCE);
        }
        for (BurnsSkyMove move : ACTIVE_MOVES) {
            if (move.user == user && move.age < THROW) return move.future;
        }
        List<PokemonBattle> battles = findBattles(user, context);
        List<Entity> targets = findTargets(user, battles, context);
        if (targets.isEmpty()) return CompletableFuture.completedFuture(Unit.INSTANCE);

        BurnsSkyMove move = new BurnsSkyMove(user, level, targets);
        move.startRetreat(battles);
        user.getBusyLocks().add(move);
        Wormholes.LOGGER.debug("[burns-sky] Light That Burns the Sky for #{} waits {} ticks for the Z-power activation", user.getId(),
                -move.age);
        if (move.age == 0) move.sendStart();
        ACTIVE_MOVES.add(move);
        return move.future;
    }

    static int getZPowerTicksLeft(PokemonEntity user) {
        long now = user.level().getGameTime();
        Long used = Z_POWER_TIMES.remove(user.getUUID());
        if (used == null || now < used || now - used >= Z_POWER_TICKS) return Z_POWER_TICKS;
        return (int) (Z_POWER_TICKS - (now - used));
    }

    private static List<PokemonBattle> findBattles(PokemonEntity user, ActionEffectContext context) {
        Boss boss = Bosses.get(user);
        if (boss != null && !boss.getBattles().isEmpty()) return boss.getBattles();
        List<PokemonBattle> battles = new ArrayList<>();
        for (Object provider : context.getProviders()) {
            if (provider instanceof PokemonBattle battle) battles.add(battle);
        }
        return battles;
    }

    private static List<Entity> findTargets(PokemonEntity user, List<PokemonBattle> battles, ActionEffectContext context) {
        Set<Entity> targets = new LinkedHashSet<>();
        for (PokemonBattle battle : battles) {
            for (BattleSide side : battle.getSides()) {
                if (MoveFx.getPokemonOnField(side.getActivePokemon()).contains(user)) continue;
                for (BattleActor actor : side.getActors()) {
                    if (actor.getType() != ActorType.WILD) targets.addAll(MoveFx.getPokemonOnField(actor.getActivePokemon()));
                }
            }
        }
        targets.removeIf(entity -> entity.isRemoved() || entity.level() != user.level());
        if (targets.isEmpty()) targets.addAll(MoveFx.getEntities(context, TargetsProvider.class));
        targets.removeIf(entity -> entity == user || entity.level() != user.level());
        return List.copyOf(targets);
    }

    public static Vec3 mouth(Entity user, Vec3 dir) {
        return user.position().add(0, user.getBbHeight() * HEAD_HEIGHT, 0).add(dir.scale(user.getBbWidth() * MOUTH_REACH));
    }
}
