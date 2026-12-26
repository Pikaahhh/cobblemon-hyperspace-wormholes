package dev.hyperspacewormholes.wormholes.ride;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import dev.hyperspacewormholes.wormholes.Wormholes;
import dev.hyperspacewormholes.wormholes.world.Zone;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** The Pokemon that waits as a black shape in an Ultra Space Wilds world until a player comes close. */
public final class WildsShadows {
    private static final String TAG = "hyperspace_wormholes.shadow";
    private static final String ARRIVAL = "hyperspace_wormholes.wilds";
    private static final double REVEAL_RANGE = 14;
    private static final double NOTICE_RANGE = 8;
    private static final int CROUCH_TICKS = 14;
    private static final double RUN_SPEED = 0.4;
    private static final double LEAP_SPEED = 0.9;
    private static final double CIRCLE_HEIGHT = 40;
    private static final double CIRCLE_RADIUS = 10;
    private static final double CIRCLE_SPEED = 0.35;
    private static final double SWOOP_SINK = 0.45;
    private static final double SWOOP_TURN = 2.5 * Math.PI;
    private static final double SWOOP_LEVEL = 0.85;
    private static final double SWOOP_FACE = 0.8;
    private static final float SWOOP_PITCH = 55, SWOOP_PITCH_STEP = 4;
    private static final int SWEEP_TICKS = 20;
    private static final Object BUSY = new Object();
    private static final Map<ResourceKey<Level>, Hide> HIDES = Map.of(
            Wormholes.WILDS_CLIFF, new Hide(null, null, 2),
            Wormholes.WILDS_CRAG, new Hide(new Vec3(4122.5, 76, -5.5), null, 4),
            Wormholes.WILDS_CAVE, new Hide(new Vec3(8218.5, 67, -6.5), new Vec3(8219.5, 67, 0.5), 4),
            Wormholes.WILDS_WATER, new Hide(new Vec3(12313.5, 76, -10.5), new Vec3(12313.5, 76, -7.5), 3));

    private record Hide(@Nullable Vec3 ledge, @Nullable Vec3 mouth, double arc) {}

    private static final class Shadow {
        final ServerLevel level;
        final PokemonEntity entity;
        final Vec3 spot;
        final Hide hide;
        int age;
        int leapTicks = -1;
        Vec3 from = Vec3.ZERO;
        double fromAngle;
        @Nullable UUID trigger;

        Shadow(ServerLevel level, PokemonEntity entity, Vec3 spot, Hide hide) {
            this.level = level;
            this.entity = entity;
            this.spot = spot;
            this.hide = hide;
        }
    }

    private record Trip(ResourceKey<Level> world, @Nullable UUID player) {}

    private static final List<Shadow> HIDDEN = new ArrayList<>();
    private static final Map<Trip, UUID> CURRENT = new HashMap<>();
    private static final List<PokemonEntity> STALE = new ArrayList<>();

    private WildsShadows() {}

    public static void register() {
        ServerEntityEvents.ENTITY_LOAD.register(WildsShadows::onLoad);
        ServerTickEvents.END_SERVER_TICK.register(WildsShadows::tick);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            HIDDEN.clear();
            CURRENT.clear();
            STALE.clear();
        });
    }

    public static boolean isShadow(Entity entity) {
        return entity instanceof PokemonEntity pokemon && pokemon.isNoAi()
                && UltraZones.WILDS.contains(pokemon.level().dimension())
                && pokemon.getEntityData().get(PokemonEntity.getUNBATTLEABLE());
    }

    public static boolean isFlyingShadow(Entity entity) {
        return isShadow(entity) && entity.level().dimension() == Wormholes.WILDS_CLIFF;
    }

    static void hide(ServerLevel level, PokemonEntity entity, Vec3 arrival) {
        Zone zone = UltraZones.of(level);
        Hide hide = HIDES.get(level.dimension());
        if (zone == null || zone.spot() == null || hide == null) return;
        Trip trip = trip(entity, level);
        level.getEntities(EntityTypeTest.forClass(PokemonEntity.class), p -> trip.equals(trip(p, level)) && replaceable(p))
                .forEach(Entity::discard);
        entity.addTag(TAG);
        entity.addTag(ARRIVAL);
        entity.setNoAi(true);
        entity.setNoGravity(true);
        entity.setInvulnerable(true);
        entity.getEntityData().set(PokemonEntity.getHIDE_LABEL(), true);
        entity.getEntityData().set(PokemonEntity.getUNBATTLEABLE(), true);
        Vec3 spot = zone.standOn(zone.spot());
        Vec3 at = hide.ledge() != null ? hide.ledge() : circling(spot, 0);
        entity.moveTo(at.x, at.y, at.z, facing(at, arrival), 0f);
        entity.setYHeadRot(entity.getYRot());
        entity.setYBodyRot(entity.getYRot());
        CURRENT.put(trip, entity.getUUID());
        level.addFreshEntity(entity);
    }

    private static Trip trip(Entity entity, ServerLevel level) {
        return new Trip(level.dimension(), OwnEncounters.owner(entity));
    }

    private static boolean replaceable(PokemonEntity pokemon) {
        return pokemon.getTags().contains(ARRIVAL) && !pokemon.isBattling()
                && HIDDEN.stream().noneMatch(shadow -> shadow.entity == pokemon && shadow.leapTicks >= 0);
    }

    private static void onLoad(Entity entity, ServerLevel level) {
        if (!(entity instanceof PokemonEntity pokemon) || !pokemon.getTags().contains(ARRIVAL)) return;
        Zone zone = UltraZones.of(level);
        Hide hide = HIDES.get(level.dimension());
        if (zone == null || zone.spot() == null || hide == null) {
            pokemon.removeTag(ARRIVAL);
            release(pokemon);
            return;
        }
        UUID current = CURRENT.putIfAbsent(trip(pokemon, level), pokemon.getUUID());
        if (current != null && !current.equals(pokemon.getUUID())) {
            STALE.add(pokemon);
            return;
        }
        if (!pokemon.getTags().contains(TAG) || HIDDEN.stream().anyMatch(shadow -> shadow.entity == pokemon)) return;
        pokemon.getBusyLocks().add(BUSY);
        HIDDEN.add(new Shadow(level, pokemon, zone.standOn(zone.spot()), hide));
    }

    private static void tick(MinecraftServer server) {
        STALE.forEach(Entity::discard);
        STALE.clear();
        if (server.getTickCount() % SWEEP_TICKS == 0) sweep(server);
        for (Iterator<Shadow> it = HIDDEN.iterator(); it.hasNext(); ) {
            Shadow shadow = it.next();
            if (shadow.entity.isRemoved() || shadow.entity.level() != shadow.level) {
                it.remove();
                continue;
            }
            shadow.age++;
            Player near = OwnEncounters.nearest(shadow.entity, shadow.level, shadow.entity.position(), -1);
            if (shadow.leapTicks < 0) {
                idle(shadow, near);
                if (near != null && (near.distanceToSqr(shadow.spot) < REVEAL_RANGE * REVEAL_RANGE
                        || near.distanceToSqr(shadow.entity) < NOTICE_RANGE * NOTICE_RANGE)) {
                    shadow.leapTicks = 0;
                    shadow.trigger = near.getUUID();
                    WormholeSounds.cry(shadow.entity);
                }
                continue;
            }
            shadow.leapTicks++;
            if (shadow.leapTicks < CROUCH_TICKS) {
                idle(shadow, near);
                continue;
            }
            if (shadow.leapTicks == CROUCH_TICKS) {
                shadow.from = shadow.entity.position();
                shadow.fromAngle = circleAngle(shadow);
            }
            if (move(shadow, shadow.leapTicks - CROUCH_TICKS)) {
                land(shadow);
                it.remove();
            }
        }
    }

    private static void sweep(MinecraftServer server) {
        CURRENT.keySet().stream().map(Trip::world).distinct().forEach(world -> {
            ServerLevel level = server.getLevel(world);
            if (level == null) return;
            level.getEntities(EntityTypeTest.forClass(PokemonEntity.class), pokemon -> {
                UUID current = pokemon.getTags().contains(ARRIVAL) ? CURRENT.get(trip(pokemon, level)) : null;
                return current != null && !pokemon.getUUID().equals(current) && !pokemon.isBattling();
            }).forEach(Entity::discard);
        });
        CURRENT.keySet().removeIf(trip -> gone(server.getLevel(trip.world()), trip));
    }

    private static boolean gone(@Nullable ServerLevel level, Trip trip) {
        return level == null || trip.player() != null && level.getPlayerByUUID(trip.player()) == null;
    }

    private static void idle(Shadow shadow, @Nullable Player near) {
        if (shadow.hide.ledge() == null) {
            double angle = circleAngle(shadow);
            place(shadow.entity, circling(shadow.spot, angle), (float) (angle * Mth.RAD_TO_DEG));
            return;
        }
        place(shadow.entity, shadow.hide.ledge(), near != null ? facing(shadow.hide.ledge(), near.position()) : shadow.entity.getYRot());
    }

    private static boolean move(Shadow shadow, int ticks) {
        if (shadow.hide.ledge() == null) return swoop(shadow, ticks);
        Vec3 mouth = shadow.hide.mouth() != null ? shadow.hide.mouth() : shadow.from;
        int run = (int) Math.ceil(shadow.from.distanceTo(mouth) / RUN_SPEED);
        if (ticks < run) {
            place(shadow.entity, shadow.from.lerp(mouth, ticks / (double) run), facing(shadow.from, mouth));
            return false;
        }
        if (ticks == run && isWater(shadow.level, mouth)) OwnEncounters.runForOwner(shadow.entity, () -> splash(shadow.level, mouth));
        int leap = Math.max(1, (int) Math.ceil(mouth.distanceTo(shadow.spot) / LEAP_SPEED));
        double t = Math.min(1, (ticks - run) / (double) leap);
        place(shadow.entity, mouth.lerp(shadow.spot, t).add(0, shadow.hide.arc() * 4 * t * (1 - t), 0), facing(mouth, shadow.spot));
        return t >= 1;
    }

    private static boolean swoop(Shadow shadow, int ticks) {
        int length = (int) Math.ceil(CIRCLE_HEIGHT / SWOOP_SINK);
        double progress = Math.min(1, ticks / (double) length);
        Vec3 at = spiral(shadow, progress, length);
        Vec3 before = spiral(shadow, Math.max(0, (ticks - 1) / (double) length), length);
        Vec3 velocity = at.subtract(before);
        float yaw = velocity.horizontalDistanceSqr() > 1e-4 ? facing(before, at) : shadow.entity.getYRot();
        Player look = shadow.trigger != null ? shadow.level.getPlayerByUUID(shadow.trigger) : null;
        if (look != null && progress > SWOOP_FACE) {
            yaw = Mth.rotLerp((float) smooth((progress - SWOOP_FACE) / (1 - SWOOP_FACE)), yaw, facing(at, look.position()));
        }
        float dive = (float) Mth.clamp(-Mth.atan2(velocity.y, velocity.horizontalDistance()) * Mth.RAD_TO_DEG, 0,
                SWOOP_PITCH);
        place(shadow.entity, at, yaw, Mth.approach(shadow.entity.getXRot(), progress >= 1 ? 0 : dive, SWOOP_PITCH_STEP));
        return progress >= 1;
    }

    private static Vec3 spiral(Shadow shadow, double progress, int length) {
        double circled = CIRCLE_SPEED / CIRCLE_RADIUS * length;
        double angle = shadow.fromAngle + circled * progress + (SWOOP_TURN - circled) * smooth(progress);
        double radius = CIRCLE_RADIUS * (1 - smooth(progress));
        double height = (shadow.from.y - shadow.spot.y) * (1 - smooth(Math.min(1, progress / SWOOP_LEVEL)));
        return shadow.spot.add(Math.cos(angle) * radius, height, Math.sin(angle) * radius);
    }

    private static double smooth(double progress) {
        return progress * progress * (3 - 2 * progress);
    }

    private static double circleAngle(Shadow shadow) {
        return shadow.age * CIRCLE_SPEED / CIRCLE_RADIUS;
    }

    private static Vec3 circling(Vec3 spot, double angle) {
        return spot.add(Math.cos(angle) * CIRCLE_RADIUS, CIRCLE_HEIGHT, Math.sin(angle) * CIRCLE_RADIUS);
    }

    static float facing(Vec3 from, Vec3 to) {
        return (float) (Mth.atan2(from.x - to.x, to.z - from.z) * Mth.RAD_TO_DEG);
    }

    static void place(PokemonEntity entity, Vec3 at, float yaw) {
        place(entity, at, yaw, 0);
    }

    private static void place(PokemonEntity entity, Vec3 at, float yaw, float pitch) {
        entity.setPos(at);
        entity.setXRot(pitch);
        entity.setDeltaMovement(Vec3.ZERO);
        entity.setYRot(yaw);
        entity.setYBodyRot(yaw);
        entity.setYHeadRot(yaw);
        entity.fallDistance = 0;
    }

    private static boolean isWater(ServerLevel level, Vec3 at) {
        return level.getFluidState(BlockPos.containing(at)).is(FluidTags.WATER);
    }

    private static void splash(ServerLevel level, Vec3 at) {
        level.playSound(null, at.x, at.y, at.z, SoundEvents.GENERIC_SPLASH, SoundSource.NEUTRAL, 1.2f, 1f);
        level.sendParticles(ParticleTypes.SPLASH, at.x, at.y + 0.9, at.z, 40, 0.8, 0.2, 0.8, 0.2);
    }

    private static void land(Shadow shadow) {
        OwnEncounters.runForOwner(shadow.entity, () -> {
            if (isWater(shadow.level, shadow.spot)) {
                splash(shadow.level, shadow.spot);
            } else {
                shadow.level.playSound(null, shadow.spot.x, shadow.spot.y, shadow.spot.z, SoundEvents.GENERIC_BIG_FALL,
                        SoundSource.NEUTRAL, 1.5f, 0.8f);
                shadow.level.sendParticles(ParticleTypes.POOF, shadow.spot.x, shadow.spot.y + 0.2, shadow.spot.z,
                        16, 0.6, 0.1, 0.6, 0.05);
            }
        });
        ServerPlayer player = shadow.trigger != null && shadow.level.getPlayerByUUID(shadow.trigger) instanceof ServerPlayer p
                && p.isAlive() && !p.isSpectator() ? p : null;
        Player look = player != null ? player : OwnEncounters.nearest(shadow.entity, shadow.level, shadow.spot, -1);
        if (look != null) place(shadow.entity, shadow.spot, facing(shadow.spot, look.position()));
        release(shadow.entity);
    }

    private static void release(PokemonEntity entity) {
        entity.removeTag(TAG);
        entity.setNoAi(false);
        entity.setNoGravity(false);
        entity.setInvulnerable(false);
        entity.getEntityData().set(PokemonEntity.getHIDE_LABEL(), false);
        entity.getEntityData().set(PokemonEntity.getUNBATTLEABLE(), false);
        entity.getBusyLocks().remove(BUSY);
    }
}
