package dev.hyperspacewormholes.hyperspace;

import com.bedrockk.molang.runtime.struct.QueryStruct;
import com.cobblemon.mod.common.api.entity.EntitySideDelegate;
import com.cobblemon.mod.common.entity.*;
import java.util.*;
import java.util.function.*;
import net.minecraft.core.particles.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.loot.*;
import net.minecraft.world.level.storage.loot.parameters.*;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

public class FloatingBall extends Entity implements PosableEntity {
    private static final EntityDataAccessor<Optional<UUID>> OWNER =
            SynchedEntityData.defineId(FloatingBall.class, EntityDataSerializers.OPTIONAL_UUID);
    public static final float SIZE = 0.75f;
    public static final float GOLDEN_SCALE = 1.5f;
    private static final ResourceKey<LootTable> LOOT = createLootKey("floating_poke_ball");
    private static final ResourceKey<LootTable> GOLDEN_LOOT = createLootKey("golden_floating_poke_ball");

    // HyperspaceClient fills these in because servers can't load client classes
    public static Function<FloatingBall, EntitySideDelegate<FloatingBall>> clientDelegate;
    public static Predicate<FloatingBall> canSeeBall;

    private final QueryStruct struct = new QueryStruct(new HashMap<>());
    private EntitySideDelegate<FloatingBall> delegate;
    private long born = -1;

    public FloatingBall(EntityType<? extends FloatingBall> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
    }

    private static ResourceKey<LootTable> createLootKey(String name) {
        return ResourceKey.create(Registries.LOOT_TABLE, Hyperspace.id("gameplay/" + name));
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(OWNER, Optional.empty());
    }

    public void setOwner(UUID owner) {
        entityData.set(OWNER, Optional.of(owner));
    }

    public boolean belongsTo(Entity entity) {
        return entityData.get(OWNER).map(id -> entity != null && id.equals(entity.getUUID())).orElse(true);
    }

    @Override
    public boolean isPickable() {
        return !isRemoved();
    }

    @Override
    public boolean isAttackable() { return false; }

    @Override
    public boolean hurt(DamageSource source, float amount) { return false; }

    public void pop(ServerLevel level, @Nullable ServerPlayer player) {
        if (isRemoved()) return;
        Vec3 centre = position().add(0, getSize() / 2, 0);
        LootParams params = new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, centre)
                .withOptionalParameter(LootContextParams.THIS_ENTITY, player).create(LootContextParamSets.CHEST);
        DonutPowers powers = player == null ? DonutPowers.NONE : WorldData.trip(player).powers;
        boolean goldenLoot = isGolden() || random.nextFloat() < powers.getItemChance();
        LootTable table = level.getServer().reloadableRegistries().getLootTable(goldenLoot ? GOLDEN_LOOT : LOOT);
        List<ItemStack> loot = new ArrayList<>(table.getRandomItems(params));
        for (int i = 0; i < powers.getExtraItems(); i++) {
            table.getRandomItems(params).stream().findFirst().ifPresent(loot::add);
        }
        loot.forEach(stack -> spawnAtLocation(stack, getSize() / 2));

        level.playSound(null, centre.x, centre.y, centre.z, SoundEvents.FIREWORK_ROCKET_BLAST, SoundSource.NEUTRAL, 1.5f, 1.4f);
        level.sendParticles(ParticleTypes.POOF, centre.x, centre.y, centre.z, 12, 0.4, 0.4, 0.4, 0.05);
        level.sendParticles(new DustParticleOptions(new Vector3f(0.93f, 0.2f, 0.2f), 1.5f),
                centre.x, centre.y + 0.3, centre.z, 16, 0.5, 0.3, 0.5, 0);
        level.sendParticles(new DustParticleOptions(new Vector3f(1f, 1f, 1f), 1.5f),
                centre.x, centre.y - 0.3, centre.z, 16, 0.5, 0.3, 0.5, 0);

        if (player != null) FloatingBalls.onPopped(this, player);
        discard();
    }

    @Override
    public void tick() {
        super.tick();
        if (born < 0) born = level().getGameTime();
        if (level().isClientSide()) {
            spawnSparkles();
            getDelegate().tick(this);
        } else if (tickCount % 20 == 0 && Zones.isLeftover(blockPosition(), born)) {
            discard();
        }
    }

    public long getMoney(ServerPlayer player) {
        int money = isGolden() ? 10_000 : 2_500;
        return Math.round(money * HoopaStars.getLootMultiplier(HoopaStars.getStars(player)));
    }

    public boolean isGolden() {
        return getType() == FloatingBalls.GOLDEN.get();
    }

    public float getSize() {
        if (isGolden()) return SIZE * GOLDEN_SCALE;
        return SIZE;
    }

    @Override
    public PoseType getCurrentPoseType() { return PoseType.STAND; }

    @Override
    public EntitySideDelegate<FloatingBall> getDelegate() {
        if (delegate != null) return delegate;
        delegate = level().isClientSide() ? clientDelegate.apply(this) : new EntitySideDelegate<>() {};
        return delegate;
    }

    @Override
    public QueryStruct getStruct() { return struct; }

    private void spawnSparkles() {
        if (random.nextInt(4) != 0 || !canSeeBall.test(this)) return;
        double angle = random.nextDouble() * Math.PI * 2;
        double distance = getSize() * (0.7 + random.nextDouble() * 0.5);
        double x = getX() + Math.cos(angle) * distance;
        double y = getY() + getSize() / 2 + (random.nextDouble() - 0.5) * getSize() * 1.4;
        double z = getZ() + Math.sin(angle) * distance;
        if (random.nextInt(3) == 0) {
            level().addParticle(ParticleTypes.END_ROD, x, y, z, 0, 0.01, 0);
            return;
        }
        int colour;
        if (isGolden()) {
            colour = Mth.hsvToRgb(0.1f + random.nextFloat() * 0.06f, 0.6f, 1f);
        } else {
            colour = Mth.hsvToRgb(random.nextFloat(), 0.45f, 1f);
        }
        level().addParticle(new DustParticleOptions(Vec3.fromRGB24(colour).toVector3f(), 0.6f), x, y, z, 0, 0, 0);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        born = tag.getLong("born");
        if (tag.hasUUID("owner")) setOwner(tag.getUUID("owner"));
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putLong("born", born);
        entityData.get(OWNER).ifPresent(id -> tag.putUUID("owner", id));
    }
}
