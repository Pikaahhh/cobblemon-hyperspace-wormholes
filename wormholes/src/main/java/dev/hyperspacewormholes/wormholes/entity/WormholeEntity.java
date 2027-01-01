package dev.hyperspacewormholes.wormholes.entity;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import dev.hyperspacewormholes.wormholes.ride.*;
import java.util.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.minecraft.core.particles.*;
import net.minecraft.nbt.*;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.util.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.*;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

public class WormholeEntity extends Entity {
    public static final float SIZE = 7f;
    public static final float RADIUS = 2.6f;
    public static final float RIM = RADIUS * 1.7f;
    public static final int CLOSE_TICKS = 20;
    private static final int CLOSE_DURATION = 34;
    private static final int CLOSE_SOUND_TICK = 9;
    private static final int CLOSING_SYNC_INTERVAL = 5;
    private static final double CLOSE_VIEW_RANGE = 192;
    private static final double MOUTH_REACH = 0.8;
    private static final double WELL_DEPTH = RADIUS * 1.8 * 0.6;
    private static final double MOUTH_RADIUS = RIM * 0.8;
    private static final int HOME_DELAY_TICKS = 60;
    private static final EntityDataAccessor<Integer> RINGS = defineData(EntityDataSerializers.INT);
    private static final EntityDataAccessor<String> KIND = defineData(EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Integer> LIFETIME = defineData(EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> RAINBOW = defineData(EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Float> SCALE = defineData(EntityDataSerializers.FLOAT);
    // closingTicks + 1, 0 means it's open
    private static final EntityDataAccessor<Integer> CLOSING = defineData(EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> ENTERED_BY = defineData(EntityDataSerializers.INT);
    private static final Set<UUID> COMMANDED_SINCE_START = new HashSet<>();

    private final Map<UUID, HomePoint> returnPoints = new HashMap<>();
    private final Map<UUID, Double> lastDistances = new HashMap<>();
    private @Nullable HomePoint defaultReturn;
    private @Nullable WormholeOrder order;
    private boolean singleUse;
    private boolean decorative;
    private boolean commanded;
    private int closeAtTick;
    private int closingTicks = -1;

    public WormholeEntity(EntityType<? extends WormholeEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.noCulling = true;
    }

    public static void register() {
        ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
            if (entity instanceof WormholeEntity hole && hole.commanded && !COMMANDED_SINCE_START.contains(hole.getUUID())) hole.discard();
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> COMMANDED_SINCE_START.clear());
    }

    private static <T> EntityDataAccessor<T> defineData(EntityDataSerializer<T> type) {
        return SynchedEntityData.defineId(WormholeEntity.class, type);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(RINGS, 0).define(KIND, WormholeType.BLUE.getId()).define(LIFETIME, 0)
                .define(RAINBOW, false).define(SCALE, 1f).define(CLOSING, 0).define(ENTERED_BY, RideLegend.NONE.ordinal());
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (!CLOSING.equals(key) || !level().isClientSide) return;
        // Both sides count by themselves. A small difference isn't worth a jump
        int sent = entityData.get(CLOSING) - 1;
        if (sent >= 0 && (closingTicks < 0 || Math.abs(sent - closingTicks) > CLOSING_SYNC_INTERVAL)) closingTicks = sent;
    }

    public boolean isClosing() {
        return closingTicks >= 0;
    }

    public float getClosingTicks(float partialTick) {
        return closingTicks < 0 ? -1f : closingTicks + partialTick;
    }

    public RideLegend getEnteredBy() {
        return RideLegend.byId(entityData.get(ENTERED_BY));
    }

    public float getScale() {
        return entityData.get(SCALE);
    }

    public void setScale(float scale) {
        entityData.set(SCALE, scale);
    }

    public boolean isRainbow() {
        return entityData.get(RAINBOW);
    }

    public void setRainbow(boolean rainbow) {
        entityData.set(RAINBOW, rainbow);
    }

    public int getLifetime() {
        return entityData.get(LIFETIME);
    }

    public void setLifetime(int ticks) {
        entityData.set(LIFETIME, Math.max(0, ticks));
    }

    public int getRings() {
        return entityData.get(RINGS);
    }

    public void setRings(int rings) {
        entityData.set(RINGS, Mth.clamp(rings, 0, WarpTunnel.GAME_TOP_RINGS));
    }

    public WormholeKind getKind() {
        return CustomWormholes.byId(entityData.get(KIND));
    }

    public void setKind(WormholeKind kind) {
        entityData.set(KIND, kind.getId());
    }

    public void setWormholeType(WormholeType type) {
        setKind(type);
    }

    public void setSingleUse(boolean singleUse) {
        this.singleUse = singleUse;
    }

    public void setOrder(@Nullable WormholeOrder order) {
        this.order = order;
    }

    public void setDecorative(boolean decorative) {
        this.decorative = decorative;
    }

    public Vec3 getCenter() {
        return position().add(0, SIZE / 2, 0);
    }

    public void setMadeByCommand(@Nullable WormholeOrder order) {
        this.commanded = true;
        COMMANDED_SINCE_START.add(getUUID());
        this.order = order;
    }

    public void addReturnPoint(UUID owner, HomePoint home) {
        returnPoints.put(owner, home);
        if (defaultReturn == null) defaultReturn = home;
    }

    @Override
    public void tick() {
        super.tick();
        if (isClosing()) tickClosing();
        else tickOpen();
    }

    private void tickClosing() {
        closingTicks++;
        if (level().isClientSide) return;
        if (closingTicks == CLOSE_SOUND_TICK) playCloseSound();
        if (closingTicks >= CLOSE_DURATION) discard();
        else if (closingTicks % CLOSING_SYNC_INTERVAL == 0) entityData.set(CLOSING, closingTicks + 1);
    }

    private void tickOpen() {
        if (level().isClientSide) {
            spawnSwirlParticles();
            return;
        }
        int lifetime = getLifetime();
        int expiresAt = decorative ? lifetime - CLOSE_TICKS : lifetime;
        boolean expired = lifetime > 0 && tickCount >= expiresAt;
        if (expired || closeAtTick > 0 && tickCount >= closeAtTick) close();
        else if (closeAtTick <= 0 && !decorative && tickCount % 2 == 0) pullInRiders();
    }

    private void pullInRiders() {
        for (ServerPlayer player : level().getEntitiesOfClass(ServerPlayer.class, getBoundingBox().inflate(6))) {
            Entity rider = player.getVehicle() != null ? player.getVehicle() : player;
            boolean isWayHome = defaultReturn != null;
            boolean hasEntered = isWayHome ? sendHome(player, rider) : startRide(player, rider);
            if (!hasEntered || !isWayHome && !singleUse && !closesOnUse()) continue;

            RideLegend legend = RideLegend.NONE;
            if (rider instanceof PokemonEntity ridden) legend = Mounts.getLegend(ridden.getPokemon());
            entityData.set(ENTERED_BY, legend.ordinal());
            if (isWayHome || order != null && !order.ride()) close();
            else closeAtTick = tickCount + RideEntries.DELAY_TICKS;
            return;
        }
    }

    private boolean sendHome(ServerPlayer player, Entity rider) {
        if (tickCount < HOME_DELAY_TICKS || !UltraWarpRide.canUseWayHome(player, this) || !isInMouth(rider)) return false;
        WaysHome.startGoingHome(player, returnPoints.getOrDefault(player.getUUID(), defaultReturn));
        return closesOnUse() && !WaysHome.isUsedByOthers(this, player);
    }

    private boolean isInMouth(Entity entity) {
        Vec3 facing = getLookAngle();
        Vec3 offset = entity.getBoundingBox().getCenter().subtract(getCenter());
        double distance = offset.dot(facing);
        double across = offset.subtract(facing.scale(distance)).length();
        Double lastDistance = lastDistances.put(entity.getUUID(), distance);
        if (lastDistance == null || lastDistance < 0) return false;
        if (distance > MOUTH_REACH || distance < -WELL_DEPTH * getScale()) return false;
        return across <= MOUTH_RADIUS * getScale() + entity.getBbWidth() / 2;
    }

    private boolean startRide(ServerPlayer player, Entity rider) {
        boolean isTouching = player.getBoundingBox().intersects(getBoundingBox()) || rider.getBoundingBox().intersects(getBoundingBox());
        if (!isTouching || !UltraWarpRide.canEnter(player, commanded)) return false;

        Vec3 direction = rider.position().subtract(position()).multiply(1, 0, 1);
        direction = direction.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : direction.normalize();
        Vec3 returnPos = new Vec3(getX(), rider.getY(), getZ()).add(direction.scale(SIZE / 2 + 5));
        float yaw = (float) (Mth.atan2(direction.z, direction.x) * Mth.RAD_TO_DEG) - 90f;

        playSound(SoundEvents.BEACON_ACTIVATE, 2f, 1.6f, getCenter());
        playSound(SoundEvents.PORTAL_TRAVEL, 0.35f, 1.8f, getCenter());
        UltraWarpRide.markEntered(player);
        if (order == null || order.ride()) RideEntries.enter(player, returnPos, yaw, order, commanded);
        else WormholeDestinations.visit(player, order, new HomePoint(level().dimension(), returnPos, yaw));
        return true;
    }

    private void playSound(SoundEvent sound, float volume, float pitch, Vec3 at) {
        level().playSound(null, at.x, at.y, at.z, sound, SoundSource.NEUTRAL, volume, pitch);
    }

    private void playCloseSound() {
        playSound(SoundEvents.BEACON_DEACTIVATE, 1.5f, 1.4f, getCenter());
    }

    private boolean closesOnUse() {
        return !UltraDimensions.isUltra(level());
    }

    public void close() {
        if (isClosing() || isRemoved()) return;
        boolean isSeen = level().hasNearbyAlivePlayer(getX(), getY(), getZ(), CLOSE_VIEW_RANGE);
        if (isSeen && level() instanceof ServerLevel server && server.isPositionEntityTicking(blockPosition())) {
            closingTicks = 0;
            entityData.set(CLOSING, 1);
            return;
        }
        playCloseSound();
        discard();
    }

    private void spawnSwirlParticles() {
        RandomSource random = level().random;
        Vec3 center = getCenter();
        Vector3f colour = isRainbow() ? Vec3.fromRGB24(Mth.hsvToRgb(random.nextFloat(), 0.75f, 1f)).toVector3f()
                : new Vector3f(getKind().getColour());
        DustParticleOptions swirl = new DustParticleOptions(colour, 1.2f);
        float scale = getScale();
        float reach = (4.6f + getRings() * 0.6f) * scale;
        for (int i = 0; i < 3; i++) {
            if (random.nextFloat() > scale * scale) continue;
            double theta = random.nextDouble() * Math.PI * 2;
            double phi = Math.acos(random.nextDouble() * 2 - 1);
            double radius = reach + random.nextDouble() * 1.5 * scale;
            double x = Math.sin(phi) * Math.cos(theta) * radius;
            double y = Math.cos(phi) * radius;
            double z = Math.sin(phi) * Math.sin(theta) * radius;
            level().addParticle(i == 0 ? ParticleTypes.END_ROD : swirl, center.x + x, center.y + y, center.z + z,
                    x * -0.07 - z * 0.06, y * -0.07, z * -0.07 + x * 0.06);
        }
        if (random.nextInt(6) != 0 || random.nextFloat() > scale) return;
        level().addParticle(ParticleTypes.ELECTRIC_SPARK, center.x + random.triangle(0, 2 * scale),
                center.y + random.triangle(0, 2 * scale), center.z + random.triangle(0, 2 * scale), 0, 0, 0);
    }

    @Override
    public boolean shouldBeSaved() {
        return defaultReturn == null && !decorative && !isClosing() && super.shouldBeSaved();
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        return getBoundingBox().inflate(3);
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < CLOSE_VIEW_RANGE * CLOSE_VIEW_RANGE;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        setRings(tag.getInt("Rings"));
        // Older worlds saved a number
        if (tag.contains("Kind")) entityData.set(KIND, tag.getString("Kind"));
        else setKind(WormholeType.bySavedId(tag.getInt("Type")));
        singleUse = tag.getBoolean("SingleUse");
        setLifetime(tag.getInt("LifeLeft"));
        commanded = tag.getBoolean("Commanded");
        order = tag.getBoolean("Waystones") ? WormholeOrder.WAYSTONES
                : WormholeOrder.CODEC.parse(NbtOps.INSTANCE, tag.get("Order")).result().orElse(null);
        // Building mods can copy the way home and that copy never closes
        if (tag.getBoolean("WayHome") && defaultReturn == null) discard();
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putInt("Rings", getRings());
        tag.putString("Kind", entityData.get(KIND));
        if (defaultReturn != null) tag.putBoolean("WayHome", true);
        if (singleUse) tag.putBoolean("SingleUse", true);
        if (commanded) tag.putBoolean("Commanded", true);
        if (order == WormholeOrder.WAYSTONES) tag.putBoolean("Waystones", true);
        else if (order != null) tag.put("Order", WormholeOrder.CODEC.encodeStart(NbtOps.INSTANCE, order).getOrThrow());
        if (getLifetime() > 0) tag.putInt("LifeLeft", Math.max(1, getLifetime() - tickCount));
    }
}
