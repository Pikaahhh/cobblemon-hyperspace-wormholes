package dev.hyperspacewormholes.wormholes.ride;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import dev.hyperspacewormholes.wormholes.Wormholes;
import dev.hyperspacewormholes.wormholes.world.Zone;
import java.util.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

// The Pokemon in the Wilds is only a shadow at first. Once you come close it leaps down to its spot, or swoops
// down from the sky
public final class WildsShadows {
    private static final String SHADOW_TAG = "hyperspace_wormholes.shadow";
    private static final String WILDS_TAG = "hyperspace_wormholes.wilds";
    private static final int CLEANUP_INTERVAL_TICKS = 20;
    private static final Object BUSY_LOCK = new Object();

    private static final List<WildsShadow> SHADOWS = new ArrayList<>();
    private static final Map<Trip, UUID> CURRENT = new HashMap<>();
    // Found while their chunk was loading, they go away on the next tick
    private static final List<PokemonEntity> TO_DISCARD = new ArrayList<>();

    private record Trip(ResourceKey<Level> world, @Nullable UUID player) {
        static Trip of(Entity entity) {
            return new Trip(entity.level().dimension(), OwnEncounters.getOwner(entity));
        }
    }

    public static void register() {
        Wormholes.onEntityLoad(WildsShadows::onLoad);
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> tick(event.getServer()));
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> {
            SHADOWS.clear();
            CURRENT.clear();
            TO_DISCARD.clear();
        });
    }

    public static boolean isShadow(Entity entity) {
        return entity instanceof PokemonEntity pokemon && pokemon.isNoAi()
                && UltraZones.WILDS.contains(pokemon.level().dimension())
                && pokemon.getEntityData().get(PokemonEntity.getUNBATTLEABLE());
    }

    public static boolean isFlyingShadow(Entity entity) {
        return isShadow(entity) && UltraZones.isSky(entity.level());
    }

    static void hideInWilds(ServerLevel level, PokemonEntity entity, Zone zone, Vec3 arrival) {
        Trip trip = Trip.of(entity);
        level.getEntities(EntityTypeTest.forClass(PokemonEntity.class), other -> trip.equals(Trip.of(other)) && canReplace(other))
                .forEach(Entity::discard);

        entity.addTag(SHADOW_TAG);
        entity.addTag(WILDS_TAG);
        setHidden(entity, true);
        Vec3 pos = WildsShadow.getStartPos(level, zone);
        StaticPokemon.standAt(entity, pos, getYawTo(pos, arrival));
        CURRENT.put(trip, entity.getUUID());
        level.addFreshEntity(entity);
    }

    private static void setHidden(PokemonEntity entity, boolean hidden) {
        entity.setNoAi(hidden);
        entity.setNoGravity(hidden);
        entity.setInvulnerable(hidden);
        entity.getEntityData().set(PokemonEntity.getHIDE_LABEL(), hidden);
        entity.getEntityData().set(PokemonEntity.getUNBATTLEABLE(), hidden);
    }

    private static boolean canReplace(PokemonEntity pokemon) {
        if (!pokemon.getTags().contains(WILDS_TAG) || pokemon.isBattling()) return false;
        return SHADOWS.stream().noneMatch(shadow -> shadow.entity == pokemon && shadow.leapTicks >= 0);
    }

    private static void onLoad(Entity entity, ServerLevel level) {
        if (!(entity instanceof PokemonEntity pokemon) || !pokemon.getTags().contains(WILDS_TAG)) return;
        Zone zone = UltraZones.getZone(level);
        if (!UltraZones.WILDS.contains(level.dimension()) || zone.spot() == null) {
            pokemon.removeTag(WILDS_TAG);
            reveal(pokemon);
            return;
        }
        UUID current = CURRENT.computeIfAbsent(Trip.of(pokemon), trip -> pokemon.getUUID());
        if (!current.equals(pokemon.getUUID())) {
            TO_DISCARD.add(pokemon);
        } else if (pokemon.getTags().contains(SHADOW_TAG) && SHADOWS.stream().noneMatch(shadow -> shadow.entity == pokemon)) {
            pokemon.getBusyLocks().add(BUSY_LOCK);
            SHADOWS.add(new WildsShadow(pokemon, zone.getStandingPos(zone.spot())));
        }
    }

    private static void tick(MinecraftServer server) {
        TO_DISCARD.forEach(Entity::discard);
        TO_DISCARD.clear();
        if (server.getTickCount() % CLEANUP_INTERVAL_TICKS == 0) removeReplaced(server);
        SHADOWS.removeIf(WildsShadow::tickUntilDone);
    }

    private static void removeReplaced(MinecraftServer server) {
        for (ResourceKey<Level> world : CURRENT.keySet().stream().map(Trip::world).distinct().toList()) {
            server.getLevel(world).getEntities(EntityTypeTest.forClass(PokemonEntity.class), WildsShadows::wasReplaced)
                    .forEach(Entity::discard);
        }
        CURRENT.keySet().removeIf(trip ->
                trip.player() != null && server.getLevel(trip.world()).getPlayerByUUID(trip.player()) == null);
    }

    private static boolean wasReplaced(PokemonEntity pokemon) {
        if (!pokemon.getTags().contains(WILDS_TAG) || pokemon.isBattling()) return false;
        UUID current = CURRENT.get(Trip.of(pokemon));
        return current != null && !current.equals(pokemon.getUUID());
    }

    static float getYawTo(Vec3 from, Vec3 to) {
        return (float) (Mth.atan2(from.x - to.x, to.z - from.z) * Mth.RAD_TO_DEG);
    }

    static void place(PokemonEntity entity, Vec3 pos, float yaw) {
        place(entity, pos, yaw, 0);
    }

    static void place(PokemonEntity entity, Vec3 pos, float yaw, float pitch) {
        entity.setPos(pos);
        entity.setXRot(pitch);
        entity.setDeltaMovement(Vec3.ZERO);
        StaticPokemon.setYaw(entity, yaw);
        entity.fallDistance = 0;
    }

    static void playThud(ServerLevel level, Vec3 pos, float volume, float pitch, int puffs, double spread, double speed) {
        level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.GENERIC_BIG_FALL, SoundSource.NEUTRAL, volume, pitch);
        level.sendParticles(ParticleTypes.POOF, pos.x, pos.y + 0.2, pos.z, puffs, spread, 0.1, spread, speed);
    }

    static void reveal(PokemonEntity entity) {
        entity.removeTag(SHADOW_TAG);
        setHidden(entity, false);
        entity.getBusyLocks().remove(BUSY_LOCK);
    }
}
