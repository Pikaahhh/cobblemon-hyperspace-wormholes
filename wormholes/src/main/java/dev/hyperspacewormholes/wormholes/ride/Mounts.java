package dev.hyperspacewormholes.wormholes.ride;

import com.cobblemon.mod.common.*;
import com.cobblemon.mod.common.api.Priority;
import com.cobblemon.mod.common.api.events.CobblemonEvents;
import com.cobblemon.mod.common.api.pokemon.PokemonProperties;
import com.cobblemon.mod.common.api.pokemon.PokemonSpecies;
import com.cobblemon.mod.common.api.riding.RidingProperties;
import com.cobblemon.mod.common.api.riding.RidingStyle;
import com.cobblemon.mod.common.api.riding.Seat;
import com.cobblemon.mod.common.api.riding.behaviour.RidingBehaviourSettings;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.cobblemon.mod.common.pokemon.FormData;
import com.cobblemon.mod.common.pokemon.Pokemon;
import com.cobblemon.mod.common.pokemon.Species;
import com.cobblemon.mod.common.pokemon.SpeciesAdditions;
import dev.hyperspacewormholes.wormholes.WormholeConfig;
import dev.hyperspacewormholes.wormholes.mixin.FormDataAccessor;
import java.util.*;
import java.util.stream.Stream;
import kotlin.Unit;
import net.minecraft.Util;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.*;
import org.jetbrains.annotations.Nullable;

public final class Mounts {
    static final String TEMPORARY_TAG = "hyperspace_wormholes.ride_mount";
    private static final double COPY_SEARCH_RADIUS = 128;
    static boolean allowDismount;

    public static void register() {
        // Mega Showdown's Necrozma can only fly and you couldn't get on from the ground
        SpeciesAdditions.INSTANCE.getObservable().subscribe(Priority.NORMAL, additions -> {
            Map<RidingStyle, RidingBehaviourSettings> riding = PokemonSpecies.getByName("necrozma").getRiding().getBehaviours();
            RidingBehaviourSettings landRiding = PokemonSpecies.getByName("solgaleo").getRiding().getBehaviours().get(RidingStyle.LAND);
            if (riding != null && landRiding != null) riding.putIfAbsent(RidingStyle.LAND, landRiding);
            addPassengerSeats();
            flyLikeLunala();
        });
        CobblemonEvents.SELECT_DRIVER.subscribe(Priority.NORMAL, event -> {
            for (LivingEntity passenger : event.getOptions()) {
                if (!(passenger instanceof Player player) || !(player.getVehicle() instanceof PokemonEntity mount)) continue;
                boolean drives = mount.getOwnerUUID() == null && mount.getFirstPassenger() == player;
                if (drives && UltraWarpRules.inWarp(mount)) event.suggest(player, 0);
            }
        });
    }

    // Mega Showdown's Dawn Wings hovers around like you do in Creative
    private static void flyLikeLunala() {
        Species necrozma = PokemonSpecies.getByName("necrozma");
        RidingBehaviourSettings lunalaFlight = PokemonSpecies.getByName("lunala").getRiding().getBehaviours().get(RidingStyle.AIR);
        Map<RidingStyle, RidingBehaviourSettings> behaviours = necrozma.getRiding().getBehaviours();
        if (behaviours == null || lunalaFlight == null) return;
        Map<RidingStyle, RidingBehaviourSettings> riding = new HashMap<>(behaviours);
        riding.put(RidingStyle.AIR, lunalaFlight);
        for (FormData form : necrozma.getForms()) {
            if (!form.getAspects().contains("dawn-fusion") || form.getRiding() != necrozma.getRiding()) continue;
            ((FormDataAccessor) (Object) form).hyperspace_wormholes$setRiding(new RidingProperties(
                    necrozma.getRiding().getSeats(), necrozma.getRiding().getConditions(), riding));
        }
    }

    private static void addPassengerSeats() {
        List<Seat> seats = PokemonSpecies.getByName("necrozma").getRiding().getSeats();
        List<Seat> solgaleoSeats = PokemonSpecies.getByName("solgaleo").getRiding().getSeats();
        if (!seats.isEmpty() && seats.size() < solgaleoSeats.size()) {
            seats.addAll(solgaleoSeats.subList(seats.size(), solgaleoSeats.size()));
        }
    }

    static @Nullable Pokemon createTemporaryMount(ServerPlayer player) {
        List<Pokemon> forms = Stream.of("solgaleo", "lunala", "necrozma prism_fusion=dusk", "necrozma prism_fusion=dawn")
                .map(form -> PokemonProperties.Companion.parse(form + " level=70").create()).filter(Mounts::isAllowedMount).toList();
        return Util.getRandomSafe(forms, player.getRandom()).orElse(null);
    }

    static boolean isTemporary(@Nullable Pokemon pokemon) {
        return pokemon != null && !pokemon.isPlayerOwned();
    }

    public static @Nullable Pokemon getMountedPokemon(@Nullable Entity entity) {
        if (entity instanceof PokemonEntity mount && mount.getPokemon().isPlayerOwned()) return mount.getPokemon();
        return null;
    }

    public static boolean isAllowedMount(Pokemon pokemon) {
        return WormholeConfig.get().allowedMounts.contains(pokemon.getSpecies().getResourceIdentifier().toString());
    }

    private static List<Pokemon> getPartyMounts(ServerPlayer player) {
        List<Pokemon> mounts = new ArrayList<>();
        for (Pokemon pokemon : Cobblemon.INSTANCE.getStorage().getParty(player)) {
            if (!pokemon.isFainted() && isAllowedMount(pokemon)) mounts.add(pokemon);
        }
        return mounts;
    }

    public static @Nullable Pokemon findMount(ServerPlayer player) {
        Pokemon ridden = getMountedPokemon(player.getVehicle());
        if (ridden != null && isAllowedMount(ridden)) return ridden;
        return getPartyMounts(player).stream().findFirst().orElse(null);
    }

    public static @Nullable Pokemon getRandomMount(ServerPlayer player) {
        return Util.getRandomSafe(getPartyMounts(player), player.getRandom()).orElse(null);
    }

    public static boolean canFly(Pokemon pokemon) {
        Map<RidingStyle, ?> behaviours = pokemon.getRiding().getBehaviours();
        return behaviours != null && behaviours.get(RidingStyle.AIR) != null;
    }

    public static RideLegend getLegend(@Nullable Pokemon pokemon) {
        if (pokemon == null) return RideLegend.NONE;
        return switch (pokemon.getSpecies().getResourceIdentifier().getPath()) {
            case "solgaleo" -> RideLegend.SOLGALEO;
            case "lunala" -> RideLegend.LUNALA;
            case "necrozma" -> {
                if (pokemon.getAspects().contains("dusk-fusion")) yield RideLegend.SOLGALEO;
                if (pokemon.getAspects().contains("dawn-fusion")) yield RideLegend.LUNALA;
                yield RideLegend.NECROZMA;
            }
            default -> RideLegend.NONE;
        };
    }

    static @Nullable PokemonEntity mountPlayer(ServerPlayer player, Pokemon pokemon, ServerLevel level, Vec3 pos, float yaw) {
        removeCopies(level, pokemon, pos);
        PokemonEntity entity;
        if (isTemporary(pokemon)) {
            entity = new PokemonEntity(level, pokemon, CobblemonEntities.POKEMON);
            entity.addTag(TEMPORARY_TAG);
            entity.setInvulnerable(true);
            StaticPokemon.standAt(entity, pos, yaw);
            PokemonProperties.Companion.parse("uncatchable").apply(entity);
            if (!level.addFreshEntity(entity)) return null;
        } else {
            entity = pokemon.sendOut(level, pos, null, sent -> {
                StaticPokemon.setYaw(sent, yaw);
                return Unit.INSTANCE;
            });
        }
        if (entity == null) return null;
        seatPlayer(player, entity);
        return entity;
    }

    static void seatPlayer(ServerPlayer player, PokemonEntity entity) {
        if (entity.getBeamMode() != 0) entity.setBeamMode(0);
        if (player.getVehicle() != entity) {
            dismount(player);
            withDismountAllowed(() -> player.startRiding(entity, true));
        }
        if (!entity.hasPassenger(player) && player.getVehicle() == entity) dismount(player);
    }

    static void seatPassengers(List<ServerPlayer> passengers, PokemonEntity entity) {
        for (ServerPlayer passenger : passengers) {
            if (passenger.getVehicle() == entity || passenger.level() != entity.level()) continue;
            dismount(passenger);
            withDismountAllowed(() -> passenger.startRiding(entity, true));
        }
    }

    static void dismount(ServerPlayer player) {
        withDismountAllowed(player::stopRiding);
    }

    static void dismountAll(PokemonEntity entity) {
        withDismountAllowed(entity::ejectPassengers);
    }

    private static void withDismountAllowed(Runnable action) {
        allowDismount = true;
        try {
            action.run();
        } finally {
            allowDismount = false;
        }
    }

    static void putAway(Pokemon pokemon, ServerPlayer near) {
        PokemonEntity entity = pokemon.getEntity();
        if (entity != null) {
            if (!isTemporary(pokemon)) pokemon.recall();
            if (!entity.isRemoved()) entity.discard();
        }
        removeCopies(near.serverLevel(), pokemon, near.position());
    }

    private static void removeCopies(ServerLevel level, Pokemon pokemon, Vec3 pos) {
        level.getEntitiesOfClass(PokemonEntity.class, new AABB(pos, pos).inflate(COPY_SEARCH_RADIUS),
                copy -> copy.getPokemon().getUuid().equals(pokemon.getUuid())).forEach(Entity::discard);
    }
}
