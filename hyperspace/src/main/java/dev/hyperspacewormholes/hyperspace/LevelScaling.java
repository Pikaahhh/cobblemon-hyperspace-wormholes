package dev.hyperspacewormholes.hyperspace;

import com.cobblemon.mod.common.Cobblemon;
import com.cobblemon.mod.common.api.Priority;
import com.cobblemon.mod.common.api.events.CobblemonEvents;
import com.cobblemon.mod.common.api.storage.party.PlayerPartyStore;
import com.cobblemon.mod.common.config.CobblemonConfig;
import com.cobblemon.mod.common.net.messages.client.storage.party.SetPartyReferencePacket;
import com.cobblemon.mod.common.pokemon.Pokemon;
import java.util.function.Predicate;
import kotlin.Unit;
import net.fabricmc.fabric.api.entity.event.v1.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.*;
import net.minecraft.world.entity.Entity;

public class LevelScaling {
    public static final int MAX_LEVEL = 200;
    private static final int NORMAL_MAX_LEVEL = 100;
    private static final int MIN_LEGENDARY_LEVEL = 80;
    private static final String BOOST_TAG = "hyperspace_boost";
    private static final RandomSource random = RandomSource.create();

    public static void register() {
        ServerLifecycleEvents.SERVER_STARTING.register(server -> raiseLevelCap());

        CobblemonEvents.EXPERIENCE_GAINED_EVENT_PRE.subscribe(Priority.LOWEST, event -> {
            Pokemon pokemon = event.getPokemon();
            // Cobblemon would let them go past 100 with the cap at 200
            int maxXp = pokemon.getExperienceGroup().getExperience(NORMAL_MAX_LEVEL);
            boolean isMaxed = pokemon.getLevel() >= NORMAL_MAX_LEVEL || pokemon.getExperience() >= maxXp;
            if (isMaxed || isOwnerInHyperspace(pokemon)) event.cancel();
            else event.setExperience(Math.min(event.getExperience(), maxXp - pokemon.getExperience()));
            return Unit.INSTANCE;
        });

        CobblemonEvents.EXPERIENCE_CANDY_USE_PRE.subscribe(Priority.LOWEST, event -> {
            if (Hyperspace.inHyperspace(event.getPlayer())) event.cancel();
            return Unit.INSTANCE;
        });

        CobblemonEvents.LEVEL_UP_EVENT.subscribe(Priority.LOWEST, event -> {
            if (isOwnerInHyperspace(event.getPokemon())) event.setNewLevel(event.getOldLevel());
            else if (event.getNewLevel() > NORMAL_MAX_LEVEL) event.setNewLevel(Math.max(event.getOldLevel(), NORMAL_MAX_LEVEL));
            return Unit.INSTANCE;
        });

        CobblemonEvents.POKEMON_CAPTURED.subscribe(Priority.NORMAL, event -> {
            onCaptured(event.getPlayer(), event.getPokemon(), event.getPokeBallEntity());
            return Unit.INSTANCE;
        });

        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            changeAll(handler.getPlayer(), LevelScaling::removeOldBoost);
            // Don't resend the party here. The client doesn't know any species yet and Cobblemon sends it soon anyway
            if (!Hyperspace.inHyperspace(handler.getPlayer())) changeAll(handler.getPlayer(), LevelScaling::unboost);
        });

        ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.register((player, origin, destination) -> {
            if (origin.dimension() == Hyperspace.HYPERSPACE) unboostAll(player);
        });

        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> {
            if (!Hyperspace.inHyperspace(newPlayer)) unboostAll(newPlayer);
        });
    }

    static void raiseLevelCap() {
        CobblemonConfig config = Cobblemon.INSTANCE.getConfig();
        config.setMaxPokemonLevel(Math.max(config.getMaxPokemonLevel(), MAX_LEVEL));
    }

    private static boolean isOwnerInHyperspace(Pokemon pokemon) {
        ServerPlayer owner = pokemon.getOwnerPlayer();
        return owner != null && Hyperspace.inHyperspace(owner);
    }

    private static void onCaptured(ServerPlayer player, Pokemon pokemon, Entity ball) {
        if (Hyperspace.inHyperspace(ball)) {
            setCaughtLevel(player, pokemon, Zones.getIslandAt(ball.blockPosition()));
            if (pokemon.getShiny()) HyperspaceAdvancements.fire(player, "shiny");
        }
        HyperspaceBosses.onCaptured(player, pokemon);
        if (pokemon.getAbility().getName().equals(BossSpawns.GUARD_ABILITY)) pokemon.updateAbility(pokemon.rollAbility());
    }

    private static void setCaughtLevel(ServerPlayer player, Pokemon pokemon, int island) {
        if (HoopaEvent.isRunning(island)) return;
        WorldData.Trip trip = WorldData.trip(player);
        if (trip == WorldData.Trip.NONE || trip.island != island) {
            trip = WorldData.get(player.server).trips.values().stream().filter(other -> other.island == island)
                    .findFirst().orElse(WorldData.Trip.NONE);
        }
        int level = DonutBoosts.rollCaughtLevel(trip.getStarsOrOne(), random);
        if (LegendaryPool.isLegendary(pokemon.getSpecies())) level = Math.max(level, MIN_LEGENDARY_LEVEL);
        setLevel(pokemon, Mth.clamp(level, 1, NORMAL_MAX_LEVEL));
    }

    public static void boostParty(ServerPlayer player, int stars) {
        boolean changed = false;
        for (Pokemon pokemon : Cobblemon.INSTANCE.getStorage().getParty(player)) {
            if (isBoosted(pokemon)) continue;
            int level = DonutBoosts.rollWildLevel(Math.max(1, stars), random);
            if (level <= pokemon.getLevel()) continue;
            CompoundTag tag = new CompoundTag();
            tag.putInt("xp", pokemon.getExperience());
            tag.putInt("level", pokemon.getLevel());
            pokemon.getPersistentData().put(BOOST_TAG, tag);
            setLevel(pokemon, level);
            changed = true;
        }
        if (changed) resendParty(player);
    }

    public static boolean isBoosted(Pokemon pokemon) {
        return pokemon.getPersistentData().contains(BOOST_TAG);
    }

    public static int getRealLevel(Pokemon pokemon) {
        int level = pokemon.getPersistentData().getCompound(BOOST_TAG).getInt("level");
        return level > 0 ? level : pokemon.getLevel();
    }

    private static boolean changeAll(ServerPlayer player, Predicate<Pokemon> change) {
        boolean changed = false;
        try {
            for (Pokemon pokemon : Cobblemon.INSTANCE.getStorage().getParty(player)) changed |= change.test(pokemon);
            for (Pokemon pokemon : Cobblemon.INSTANCE.getStorage().getPC(player)) changed |= change.test(pokemon);
        } catch (Exception e) {
            Hyperspace.LOGGER.error("Couldn't put levels back for {}", player.getName().getString(), e);
        }
        return changed;
    }

    private static void unboostAll(ServerPlayer player) {
        if (changeAll(player, LevelScaling::unboost)) resendParty(player);
    }

    private static void resendParty(ServerPlayer player) {
        PlayerPartyStore party = Cobblemon.INSTANCE.getStorage().getParty(player);
        party.sendTo(player);
        new SetPartyReferencePacket(party.getUuid()).sendToPlayer(player);
    }

    private static boolean unboost(Pokemon pokemon) {
        if (!isBoosted(pokemon)) return false;
        int xp = pokemon.getPersistentData().getCompound(BOOST_TAG).getInt("xp");
        pokemon.getPersistentData().remove(BOOST_TAG);
        pokemon.setExperienceAndUpdateLevel(xp);
        pokemon.onChange(null);
        return true;
    }

    private static void setLevel(Pokemon pokemon, int level) {
        pokemon.setLevel(level);
        pokemon.setExperienceAndUpdateLevel(pokemon.getExperienceGroup().getExperience(level));
        pokemon.onChange(null);
    }

    private static boolean removeOldBoost(Pokemon pokemon) {
        if (!pokemon.getPersistentData().contains("hyperspace_levels")) return false;
        CompoundTag tag = pokemon.getPersistentData().getCompound("hyperspace_levels");
        pokemon.getPersistentData().remove("hyperspace_levels");
        if (tag.getBoolean("in_hyperspace") && tag.contains("normal_xp")) {
            setLevel(pokemon, Mth.clamp(pokemon.getExperienceGroup().getLevel(tag.getInt("normal_xp")), 1, NORMAL_MAX_LEVEL));
        } else {
            pokemon.onChange(null);
        }
        return true;
    }
}
