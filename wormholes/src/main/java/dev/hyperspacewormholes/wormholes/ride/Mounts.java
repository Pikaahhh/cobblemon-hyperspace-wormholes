package dev.hyperspacewormholes.wormholes.ride;

import com.cobblemon.mod.common.Cobblemon;
import com.cobblemon.mod.common.CobblemonEntities;
import com.cobblemon.mod.common.api.Priority;
import com.cobblemon.mod.common.api.events.CobblemonEvents;
import com.cobblemon.mod.common.api.pokemon.PokemonProperties;
import com.cobblemon.mod.common.api.riding.RidingStyle;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.cobblemon.mod.common.pokemon.Pokemon;
import dev.hyperspacewormholes.wormholes.WormholeConfig;
import dev.hyperspacewormholes.wormholes.Wormholes;
import kotlin.Unit;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Cobblemon helpers for ride mounts: sending them out, putting them away and telling which one's which. Command rides
 * can pick a random mount (randomMount) or lend a ride-only legend owned by nobody (temporaryMount).
 */
public final class Mounts {
    private static final double COPY_SEARCH_RADIUS = 128;
    /** Entity tag of a ride-only mount (temporaryMount); saved with it, so one left by a crash is known on load. */
    static final String TEMPORARY = "hyperspace_wormholes.ride_mount";
    private static final int TEMPORARY_LEVEL = 70;
    /** Each allowed ride legend as a Cobblemon property string, matched against allowedMounts by species. */
    private static final String[] TEMPORARY_FORMS = {"solgaleo", "lunala", "necrozma prism_fusion=dusk", "necrozma prism_fusion=dawn"};
    static boolean allowDismount;

    private Mounts() {}

    /**
     * Both sides: an unowned Pokemon in the Ultra Warp (only ride-only mounts may stay there) is steered by its first
     * passenger.
     */
    public static void register() {
        CobblemonEvents.SELECT_DRIVER.subscribe(Priority.NORMAL, event -> {
            for (LivingEntity option : event.getOptions()) {
                if (option instanceof Player player && player.getVehicle() instanceof PokemonEntity mount
                        && mount.getOwnerUUID() == null && mount.getFirstPassenger() == player
                        && mount.level().dimension() == Wormholes.ULTRA_WARP) {
                    event.suggest(player, 0);
                }
            }
            return Unit.INSTANCE;
        });
    }

    /** A new ride-only mount, a random one of the allowed ride legends, or null if the config allows none. */
    static @Nullable Pokemon temporaryMount(ServerPlayer player) {
        List<Pokemon> forms = new ArrayList<>();
        for (String form : TEMPORARY_FORMS) {
            Pokemon pokemon = PokemonProperties.Companion.parse(form + " level=" + TEMPORARY_LEVEL).create();
            if (isAllowed(pokemon)) forms.add(pokemon);
        }
        return forms.isEmpty() ? null : forms.get(player.getRandom().nextInt(forms.size()));
    }

    static boolean isTemporary(@Nullable Pokemon pokemon) {
        return pokemon != null && !pokemon.isPlayerOwned();
    }

    public static @Nullable Pokemon pokemonOf(@Nullable Entity entity) {
        return entity instanceof PokemonEntity mount && mount.getPokemon().isPlayerOwned() ? mount.getPokemon() : null;
    }

    public static boolean isAllowed(Pokemon pokemon) {
        ResourceLocation species = pokemon.getSpecies().getResourceIdentifier();
        if (!WormholeConfig.get().allowedMounts.contains(species.toString())) return false;
        return !species.getPath().equals("necrozma")
                || pokemon.getAspects().contains("dusk-fusion") || pokemon.getAspects().contains("dawn-fusion");
    }

    public static @Nullable Pokemon findMount(ServerPlayer player) {
        Pokemon ridden = pokemonOf(player.getVehicle());
        if (ridden != null && isAllowed(ridden)) return ridden;
        for (Pokemon pokemon : Cobblemon.INSTANCE.getStorage().getParty(player)) {
            if (pokemon != null && !pokemon.isFainted() && isAllowed(pokemon)) return pokemon;
        }
        return null;
    }

    public static @Nullable Pokemon randomMount(ServerPlayer player) {
        List<Pokemon> eligible = new ArrayList<>();
        for (Pokemon pokemon : Cobblemon.INSTANCE.getStorage().getParty(player)) {
            if (pokemon != null && !pokemon.isFainted() && isAllowed(pokemon)) eligible.add(pokemon);
        }
        return eligible.isEmpty() ? null : eligible.get(player.getRandom().nextInt(eligible.size()));
    }

    public static boolean canFly(Pokemon pokemon) {
        Map<RidingStyle, ?> behaviours = pokemon.getRiding().getBehaviours();
        return behaviours != null && behaviours.get(RidingStyle.AIR) != null;
    }

    public static RideLegend kindOf(@Nullable Pokemon pokemon) {
        if (pokemon == null) return RideLegend.NONE;
        return switch (pokemon.getSpecies().getResourceIdentifier().getPath()) {
            case "solgaleo" -> RideLegend.SOLGALEO;
            case "lunala" -> RideLegend.LUNALA;
            case "necrozma" -> pokemon.getAspects().contains("dusk-fusion") ? RideLegend.SOLGALEO
                    : pokemon.getAspects().contains("dawn-fusion") ? RideLegend.LUNALA : RideLegend.NECROZMA;
            default -> RideLegend.NONE;
        };
    }

    static @Nullable PokemonEntity mount(ServerPlayer player, Pokemon pokemon, ServerLevel level, Vec3 pos, float yaw) {
        removeCopies(level, pokemon, pos);
        PokemonEntity entity;
        if (isTemporary(pokemon)) {
            entity = new PokemonEntity(level, pokemon, CobblemonEntities.POKEMON);
            entity.addTag(TEMPORARY);
            entity.setInvulnerable(true);
            entity.moveTo(pos.x, pos.y, pos.z, yaw, 0f);
            entity.setYHeadRot(yaw);
            entity.setYBodyRot(yaw);
            PokemonProperties.Companion.parse("uncatchable").apply(entity);
            if (!level.addFreshEntity(entity)) entity = null;
        } else {
            entity = pokemon.sendOut(level, pos, null, e -> {
                e.setYRot(yaw);
                e.setYHeadRot(yaw);
                e.setYBodyRot(yaw);
                return Unit.INSTANCE;
            });
        }
        if (entity != null) seat(player, entity);
        return entity;
    }

    static void seat(ServerPlayer player, PokemonEntity entity) {
        if (entity.getBeamMode() != 0) entity.setBeamMode(0);
        if (player.getVehicle() != null && player.getVehicle() != entity) dismount(player);
        if (player.getVehicle() != entity) unguarded(() -> player.startRiding(entity, true));
        if (!entity.hasPassenger(player) && player.getVehicle() == entity) dismount(player);
    }

    static void seatPassengers(List<ServerPlayer> passengers, PokemonEntity entity) {
        for (ServerPlayer p : passengers) {
            if (p.getVehicle() == entity || p.level() != entity.level()) continue;
            if (p.getVehicle() != null) dismount(p);
            unguarded(() -> p.startRiding(entity, true));
        }
    }

    static void dismount(ServerPlayer player) {
        unguarded(player::stopRiding);
    }

    private static void unguarded(Runnable action) {
        allowDismount = true;
        try {
            action.run();
        } finally {
            allowDismount = false;
        }
    }

    static void putAway(Pokemon pokemon, ServerPlayer near) {
        PokemonEntity entity = pokemon.getEntity();
        if (entity != null && isTemporary(pokemon)) {
            if (!entity.isRemoved()) entity.discard();
        } else if (entity != null) {
            pokemon.recall();
            if (!entity.isRemoved()) entity.discard();
        }
        removeCopies(near.serverLevel(), pokemon, near.position());
    }

    static void removeCopies(ServerLevel level, Pokemon pokemon, Vec3 pos) {
        UUID id = pokemon.getUuid();
        level.getEntitiesOfClass(PokemonEntity.class, new AABB(pos, pos).inflate(COPY_SEARCH_RADIUS),
                e -> e.getPokemon().getUuid().equals(id)).forEach(Entity::discard);
    }
}
