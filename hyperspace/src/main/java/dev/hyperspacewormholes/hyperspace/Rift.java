package dev.hyperspacewormholes.hyperspace;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.Vec3;

public class Rift extends Entity {
    public static final EntityType<Rift> TYPE = Registry.register(BuiltInRegistries.ENTITY_TYPE, Hyperspace.id("rift"),
            EntityType.Builder.<Rift>of(Rift::new, MobCategory.MISC).sized(0.5f, 0.5f).fireImmune().noSave().noSummon()
                    .clientTrackingRange(10).updateInterval(20).build("rift"));
    private static final double HEIGHT = 1.5;

    public static final int FADE_TICKS = 100;
    public static final int STIR_TICKS = 200;
    public static final int LOCK_TICKS = 20;
    public static final int OPENING_TICKS = 61;
    public static final int GATE_OPENS_AT = 45;
    public static final int CLOSING_TICKS = 20;
    public static final int SPLICE_HEAD_START = 30;

    private static final EntityDataAccessor<Boolean> IS_PORTAL = SynchedEntityData.defineId(Rift.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Long> START_TIME = SynchedEntityData.defineId(Rift.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Long> END_TIME = SynchedEntityData.defineId(Rift.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Long> STIRRED_TIME = SynchedEntityData.defineId(Rift.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Boolean> UNSTABLE = SynchedEntityData.defineId(Rift.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> LOCKED = SynchedEntityData.defineId(Rift.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Long> LOCKED_TIME = SynchedEntityData.defineId(Rift.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Component> LABEL = SynchedEntityData.defineId(Rift.class, EntityDataSerializers.COMPONENT);

    float labelFade;
    double labelUpdatedAt;
    private float lastTime;
    private long lastStartTime;

    public Rift(EntityType<? extends Rift> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
    }

    // Just loading the class registers the entity
    public static void register() {}

    public static Rift spawnDistortion(ServerLevel level, Vec3 base, Vec3 normal, long startTime, Component label) {
        return spawn(level, base, normal, false, startTime, false, label);
    }

    public static Rift spawnPortal(ServerLevel level, Vec3 base, Vec3 normal, boolean unstable) {
        long startTime = level.getGameTime();
        if (unstable) startTime -= SPLICE_HEAD_START;
        return spawn(level, base, normal, true, startTime, unstable, Component.empty());
    }

    public static Rift spawnOpened(ServerLevel level, Vec3 base, Vec3 normal, boolean unstable) {
        return spawn(level, base, normal, true, level.getGameTime() - OPENING_TICKS, unstable, Component.empty());
    }

    private static Rift spawn(ServerLevel level, Vec3 base, Vec3 normal, boolean portal, long startTime, boolean unstable,
                              Component label) {
        Rift rift = new Rift(TYPE, level);
        rift.setPos(base.x, base.y + HEIGHT, base.z);
        rift.setYRot(HoopaFeed.getYawTo(Vec3.ZERO, normal));
        rift.entityData.set(IS_PORTAL, portal);
        rift.entityData.set(START_TIME, startTime);
        rift.entityData.set(UNSTABLE, unstable);
        rift.entityData.set(LABEL, label);
        level.addFreshEntity(rift);
        return rift;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(IS_PORTAL, false);
        builder.define(START_TIME, 0L);
        builder.define(END_TIME, 0L);
        builder.define(STIRRED_TIME, 0L);
        builder.define(UNSTABLE, false);
        builder.define(LOCKED, false);
        builder.define(LOCKED_TIME, 0L);
        builder.define(LABEL, Component.empty());
    }

    // The animation jumps back when the server corrects the time
    float keepSteady(float time) {
        lastTime = getStartTime() == lastStartTime ? Math.max(lastTime, time) : time;
        lastStartTime = getStartTime();
        return lastTime;
    }

    public boolean isPortal() {
        return entityData.get(IS_PORTAL);
    }

    public long getStartTime() {
        return entityData.get(START_TIME);
    }

    public long getEndTime() {
        return entityData.get(END_TIME);
    }

    public long getStirredTime() {
        return entityData.get(STIRRED_TIME);
    }

    public boolean isUnstable() {
        return entityData.get(UNSTABLE);
    }

    public boolean isLocked() {
        return entityData.get(LOCKED);
    }

    public long getLockedTime() {
        return entityData.get(LOCKED_TIME);
    }

    public Component getLabel() {
        return entityData.get(LABEL);
    }

    public void setLocked(boolean locked) {
        if (locked == isLocked()) return;
        entityData.set(LOCKED, locked);
        entityData.set(LOCKED_TIME, level().getGameTime());
    }

    public boolean isOpen() {
        return isPortal() && getEndTime() == 0 && level().getGameTime() - getStartTime() >= OPENING_TICKS;
    }

    public void stir() {
        entityData.set(STIRRED_TIME, level().getGameTime());
    }

    public void end() {
        if (getEndTime() != 0) return;
        entityData.set(END_TIME, level().getGameTime());
        if (isPortal()) playRiftSound(SoundEvents.BEACON_DEACTIVATE, 0.8f, 1.6f);
    }

    private void playRiftSound(SoundEvent sound, float volume, float pitch) {
        level().playSound(null, getX(), getY(), getZ(), sound, SoundSource.BLOCKS, volume, pitch);
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide()) return;
        long now = level().getGameTime();
        if (isPortal() && getEndTime() == 0 && now - getStartTime() == GATE_OPENS_AT) {
            playRiftSound(SoundEvents.BEACON_ACTIVATE, 1f, 1.5f);
            playRiftSound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.5f, 0.7f);
        }

        int endTicks = isPortal() ? CLOSING_TICKS : FADE_TICKS;
        if (getEndTime() != 0 && now - getEndTime() > endTicks + 2) discard();
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 192 * 192;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean isAttackable() {
        return false;
    }

    @Override
    public boolean ignoreExplosion(Explosion explosion) {
        return true;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}
}
