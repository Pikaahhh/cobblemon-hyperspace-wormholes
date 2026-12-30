package dev.hyperspacewormholes.hyperspace;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.*;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.*;
import org.jetbrains.annotations.Nullable;

public class FloatingBalls {
    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, Hyperspace.MOD_ID);
    public static final DeferredHolder<EntityType<?>, EntityType<FloatingBall>> TYPE = register("floating_poke_ball", FloatingBall.SIZE);
    public static final DeferredHolder<EntityType<?>, EntityType<FloatingBall>> GOLDEN =
            register("golden_floating_poke_ball", FloatingBall.SIZE * FloatingBall.GOLDEN_SCALE);
    private static final int BALLS_PER_ISLAND = 6;
    private static final int MAX_TRIES = 400;
    private static final Map<Integer, Integer> ballCounts = new HashMap<>();
    private static final Map<Integer, Integer> popCounts = new HashMap<>();

    public static void register(IEventBus modBus) {
        ENTITIES.register(modBus);
    }

    private static DeferredHolder<EntityType<?>, EntityType<FloatingBall>> register(String name, float size) {
        return ENTITIES.register(name, () -> EntityType.Builder.<FloatingBall>of(FloatingBall::new, MobCategory.MISC)
                .sized(size, size).fireImmune().clientTrackingRange(8).build(name));
    }

    public static void scatter(ServerLevel level, BlockPos centre, int slot, Zones.Zone zone) {
        List<Vec3> placed = new ArrayList<>();
        int spawned = 0;
        for (boolean strict : new boolean[]{true, false}) {
            for (int i = 0; i < MAX_TRIES && placed.size() < BALLS_PER_ISLAND; i++) {
                Vec3 pos = findSpot(level, centre, slot, zone, strict);
                if (pos == null || placed.stream().anyMatch(other -> other.distanceToSqr(pos) < 6 * 6)) continue;
                if (spawn(level, TYPE.get().create(level), pos)) spawned++;
                placed.add(pos);
            }
        }
        ballCounts.put(Zones.FIRST_ID + slot, spawned);
        popCounts.remove(Zones.FIRST_ID + slot);
    }

    static void onPopped(FloatingBall ball, ServerPlayer player) {
        HyperspaceAdvancements.fire(player, "popped");
        if (ball.isGolden()) {
            HyperspaceAdvancements.fire(player, "golden");
            return;
        }
        int island = Zones.getIslandAt(ball.blockPosition());
        if (popCounts.merge(island, 1, Integer::sum) < ballCounts.getOrDefault(island, Integer.MAX_VALUE)) return;
        for (ServerPlayer other : player.serverLevel().players()) {
            WorldData.Trip trip = WorldData.trip(other);
            if (trip != WorldData.Trip.NONE && trip.island == island) HyperspaceAdvancements.fire(other, "all_popped");
        }
    }

    public static boolean spawnGolden(ServerLevel level, int island, UUID owner) {
        if (!Zones.isZone(island)) return false;
        int slot = island - Zones.FIRST_ID;
        for (int i = 0; i < MAX_TRIES * 2; i++) {
            boolean strict = i < MAX_TRIES;
            Vec3 pos = findSpot(level, Zones.getCentre(slot), slot, Zones.get(island), strict);
            if (pos == null) continue;
            FloatingBall ball = GOLDEN.get().create(level);
            ball.setOwner(owner);
            return spawn(level, ball, pos);
        }
        return false;
    }

    private static @Nullable Vec3 findSpot(ServerLevel level, BlockPos centre, int slot, Zones.Zone zone, boolean strict) {
        RandomSource random = level.getRandom();
        double angle = random.nextDouble() * Math.PI * 2;
        double distance = Math.sqrt(random.nextDouble()) * (Zones.getEdgeRadius(slot, angle) - 3);
        int x = centre.getX() + (int) Math.round(Math.cos(angle) * distance);
        int z = centre.getZ() + (int) Math.round(Math.sin(angle) * distance);
        int topY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        if (topY <= level.getMinBuildHeight()) return null;

        BlockPos ground = new BlockPos(x, topY - 1, z);
        if (level.getBlockState(ground).getCollisionShape(level, ground).isEmpty()) return null;
        if (!hasSpace(level, ground, strict)) return null;

        Vec3 pos = new Vec3(x + 0.5, topY + 0.75, z + 0.5);
        boolean nearPortal = pos.distanceToSqr(zone.x, pos.y, zone.z) < 5 * 5
                || pos.distanceToSqr(zone.portalX, pos.y, zone.portalZ) < 5 * 5;
        if (nearPortal) return null;
        return pos;
    }

    private static boolean hasSpace(ServerLevel level, BlockPos ground, boolean strict) {
        for (BlockPos pos : BlockPos.betweenClosed(ground.offset(-1, 1, -1), ground.offset(1, 3, 1))) {
            BlockState state = level.getBlockState(pos);
            if (state.isAir()) continue;
            if (strict || !state.getCollisionShape(level, pos).isEmpty() || !state.getFluidState().isEmpty()) return false;
        }
        return true;
    }

    private static boolean spawn(ServerLevel level, FloatingBall ball, Vec3 pos) {
        ball.moveTo(pos.x, pos.y, pos.z, level.getRandom().nextFloat() * 360f, 0f);
        return level.addFreshEntity(ball);
    }

    public static void clearGolden(ServerLevel level, int island) {
        AABB box = new AABB(Zones.getCentre(island - Zones.FIRST_ID)).inflate(150, 256, 150);
        level.getEntitiesOfClass(FloatingBall.class, box, FloatingBall::isGolden).forEach(Entity::discard);
    }
}
