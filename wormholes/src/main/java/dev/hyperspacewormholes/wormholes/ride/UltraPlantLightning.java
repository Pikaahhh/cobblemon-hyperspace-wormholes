package dev.hyperspacewormholes.wormholes.ride;

import dev.hyperspacewormholes.wormholes.Wormholes;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

public final class UltraPlantLightning {
    private static final int STRIKE_EVERY_TICKS = 70;
    private static final int STRIKE_RANGE = 72;
    private static final int FLOOR_TRIES = 8;
    private static final float STATUE_CHANCE = 0.3f;

    public static void register() {
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> tick(event.getServer()));
    }

    public static boolean isUltraPlant(Level level) {
        return level.dimension() == Wormholes.ULTRA_PLANT;
    }

    private static void tick(MinecraftServer server) {
        ServerLevel level = server.getLevel(Wormholes.ULTRA_PLANT);
        if (level == null) return;
        RandomSource random = level.getRandom();
        for (ServerPlayer player : level.players()) {
            if (random.nextInt(STRIKE_EVERY_TICKS) != 0) continue;
            boolean struck = random.nextFloat() < STATUE_CHANCE
                    && PlantStatues.strike(level, player.position(), STRIKE_RANGE);
            for (int tries = 0; tries < FLOOR_TRIES && !struck; tries++) struck = strikeFloor(level, player.blockPosition());
        }
    }

    private static boolean strikeFloor(ServerLevel level, BlockPos around) {
        int x = around.getX() + level.getRandom().nextIntBetweenInclusive(-STRIKE_RANGE, STRIKE_RANGE);
        int z = around.getZ() + level.getRandom().nextIntBetweenInclusive(-STRIKE_RANGE, STRIKE_RANGE);
        BlockPos column = new BlockPos(x, 0, z);
        if (!level.isLoaded(column)) return false;
        BlockPos target = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, column);
        int floor = LandingGround.getGeneratedHeight(level, Heightmap.Types.WORLD_SURFACE_WG, x, z);
        if (target.getY() > floor + 1) return false;
        level.addFreshEntity(createBolt(level, Vec3.atBottomCenterOf(target)));
        return true;
    }

    static LightningBolt createBolt(ServerLevel level, Vec3 pos) {
        LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level);
        bolt.moveTo(pos);
        bolt.setVisualOnly(true);
        return bolt;
    }
}
