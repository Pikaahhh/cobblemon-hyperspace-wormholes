package dev.hyperspacewormholes.wormholes.boss;

import com.cobblemon.mod.common.CobblemonEntities;
import com.cobblemon.mod.common.api.Priority;
import com.cobblemon.mod.common.api.battles.model.PokemonBattle;
import com.cobblemon.mod.common.api.events.CobblemonEvents;
import com.cobblemon.mod.common.api.pokemon.PokemonProperties;
import com.cobblemon.mod.common.entity.pokeball.EmptyPokeBallEntity;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.cobblemon.mod.common.pokemon.Pokemon;
import dev.hyperspacewormholes.wormholes.Wormholes;
import java.util.*;
import kotlin.Unit;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

public final class BossCatching {
    private static final Map<EmptyPokeBallEntity, Boss> THROWN_BALLS = new IdentityHashMap<>();

    static void register() {
        CobblemonEvents.POKE_BALL_CAPTURE_CALCULATED.subscribe(Priority.LOWEST, event -> {
            Boss boss = Bosses.get(event.getPokemonEntity());
            if (boss == null) return Unit.INSTANCE;
            THROWN_BALLS.put(event.getPokeBallEntity(), boss);
            if (event.getCaptureResult().isSuccessfulCapture()) catchCopy(boss, event.getPokeBallEntity());
            return Unit.INSTANCE;
        });
        CobblemonEvents.THROWN_POKEBALL_HIT.subscribe(Priority.HIGHEST, event -> {
            Boss boss = Bosses.get(event.getPokemon());
            if (boss == null) return Unit.INSTANCE;
            if (event.getPokeBall().getOwner() instanceof ServerPlayer player) {
                if (boss.isFighting(player)) return Unit.INSTANCE;
                player.sendSystemMessage(Component.translatableWithFallback("hyperspace_wormholes.boss.battle_first",
                        "Battle %s to catch it.", boss.getName()).withStyle(ChatFormatting.RED));
            }
            event.cancel();
            return Unit.INSTANCE;
        });
    }

    private static void catchCopy(Boss boss, EmptyPokeBallEntity ball) {
        try {
            Pokemon caughtPokemon = boss.entity.getPokemon().clone(true, boss.entity.registryAccess());
            caughtPokemon.getPersistentData().remove(Boss.DATA_TAG);
            caughtPokemon.setScaleModifier(1f);
            PokemonEntity caughtEntity = new PokemonEntity(boss.entity.level(), caughtPokemon, CobblemonEntities.POKEMON);
            PokemonProperties.Companion.parse("uncatchable=false").apply(caughtEntity);
            caughtPokemon.heal();
            caughtEntity.moveTo(boss.entity.getX(), boss.entity.getY(), boss.entity.getZ(), boss.entity.getYRot(), 0f);
            ball.setCapturingPokemon(caughtEntity);
        } catch (RuntimeException e) {
            Wormholes.LOGGER.error("Couldn't make the caught copy of a boss", e);
        }
    }

    public static @Nullable PokemonBattle getBallBattle(PokemonEntity target, EmptyPokeBallEntity ball, @Nullable PokemonBattle original) {
        Boss boss = Bosses.get(target);
        if (boss == null) return original;
        if (target.isBusy() || !(ball.getOwner() instanceof ServerPlayer thrower)) return null;
        return boss.findBattle(thrower.getUUID());
    }

    // Cobblemon hides the boss while a ball's on it. This makes sure it's back once the ball is gone
    static void tick() {
        THROWN_BALLS.entrySet().removeIf(ball -> {
            if (!ball.getKey().isRemoved()) return false;
            Boss boss = ball.getValue();
            boss.entity.getBusyLocks().remove(ball.getKey());
            if (boss.entity.isInvisible()) restoreVisibility(boss.entity);
            return true;
        });
    }

    private static void restoreVisibility(PokemonEntity entity) {
        if (entity.isRemoved()) return;
        entity.setInvisible(false);
        entity.setSilent(false);
        entity.setBeamMode(0);
        entity.setPhasingTargetId(-1);
    }

    static void clear() {
        THROWN_BALLS.clear();
    }
}
