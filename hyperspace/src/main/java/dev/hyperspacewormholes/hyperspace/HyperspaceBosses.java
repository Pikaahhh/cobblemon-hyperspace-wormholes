package dev.hyperspacewormholes.hyperspace;

import com.cobblemon.mod.common.api.Priority;
import com.cobblemon.mod.common.api.battles.model.PokemonBattle;
import com.cobblemon.mod.common.api.battles.model.actor.*;
import com.cobblemon.mod.common.api.events.CobblemonEvents;
import com.cobblemon.mod.common.api.pokemon.PokemonProperties;
import com.cobblemon.mod.common.battles.pokemon.BattlePokemon;
import com.cobblemon.mod.common.pokemon.Pokemon;
import java.util.*;
import kotlin.Unit;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.Nullable;

public class HyperspaceBosses {
    private static final String REVERT_MEGA = "mega_evolution=none";
    private static final Set<Pokemon> faintedInBattle = Collections.newSetFromMap(new WeakHashMap<>());

    public static void register() {
        CobblemonEvents.BATTLE_STARTED_PRE.subscribe(Priority.NORMAL, event -> {
            ServerPlayer player = findWrongPlayer(event.getBattle());
            if (player != null) {
                event.cancel();
                player.sendSystemMessage(Component.literal("That Pokemon belongs to someone else!").withStyle(ChatFormatting.RED));
            }
            return Unit.INSTANCE;
        });
        CobblemonEvents.THROWN_POKEBALL_HIT.subscribe(Priority.NORMAL, event -> {
            Entity thrower = event.getPokeBall().getOwner();
            if (thrower != null && belongsToSomeoneElse(event.getPokemon().getPokemon(), thrower)) event.cancel();
            return Unit.INSTANCE;
        });
        CobblemonEvents.BATTLE_FAINTED.subscribe(Priority.NORMAL, event -> {
            BattlePokemon killed = event.getKilled();
            if (killed.getActor().getType() != ActorType.WILD) return Unit.INSTANCE;
            faintedInBattle.add(killed.getEffectedPokemon());
            MegaStones.give(event.getBattle().getPlayers(), killed.getEffectedPokemon());
            return Unit.INSTANCE;
        });
    }

    private static @Nullable ServerPlayer findWrongPlayer(PokemonBattle battle) {
        for (BattleActor actor : battle.getActors()) {
            for (BattlePokemon pokemon : actor.getPokemonList()) {
                for (ServerPlayer player : battle.getPlayers()) {
                    if (belongsToSomeoneElse(pokemon.getEffectedPokemon(), player)) return player;
                }
            }
        }
        return null;
    }

    static boolean belongsToSomeoneElse(Pokemon pokemon, Entity player) {
        UUID owner = BossSpawns.getOwner(pokemon);
        return owner != null && BossSpawns.isBoss(pokemon) && !owner.equals(player.getUUID());
    }

    public static boolean hasFaintedInBattle(Pokemon pokemon) {
        return faintedInBattle.contains(pokemon);
    }

    public static void onCaptured(ServerPlayer player, Pokemon pokemon) {
        CompoundTag data = pokemon.getPersistentData();
        Set<String> reverts = new LinkedHashSet<>();
        reverts.add(data.getString(BossSpawns.REVERT_FORM));
        if (pokemon.getAspects().stream().anyMatch(aspect -> aspect.startsWith("mega"))) reverts.add(REVERT_MEGA);
        reverts.remove("");

        // Do it again a bit later in case the form comes back after the catch
        for (int delay : new int[]{0, 20, 100}) {
            Scenes.runLater(delay, () -> reverts.forEach(properties -> PokemonProperties.Companion.parse(properties).apply(pokemon)));
        }

        if (!BossSpawns.isBoss(pokemon)) return;
        for (String key : List.of(BossSpawns.BOSS, BossSpawns.OWNER, BossSpawns.REVERT_FORM)) data.remove(key);
        if (!data.contains(BossSpawns.CUSTOM_SIZE)) pokemon.setScaleModifier(1f);
        data.remove(BossSpawns.CUSTOM_SIZE);
        pokemon.setCurrentHealth(Math.min(pokemon.getCurrentHealth(), pokemon.getMaxHealth()));
    }
}
