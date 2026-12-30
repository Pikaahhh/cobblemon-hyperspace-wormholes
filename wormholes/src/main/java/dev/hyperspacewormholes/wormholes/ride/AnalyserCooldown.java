package dev.hyperspacewormholes.wormholes.ride;

import com.cobblemon.mod.common.CobblemonBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

final class AnalyserCooldown {
    private static final long OVERHEAT_TICKS = 5 * 60 * 20;
    private static final long BATTERY_OVERHEAT_TICKS = 30 * 20;
    private static final long ERROR_TICKS = 5 * 20;
    private static final double SMOKE_SPREAD = 0.15;
    private static final double SMOKE_RISE = 0.05;

    static void start(ServerLevel level, BlockPos analyser, AnalyserData data, boolean usedBattery) {
        long overheatTicks = usedBattery ? BATTERY_OVERHEAT_TICKS : OVERHEAT_TICKS;
        data.overheatedUntil.put(analyser.asLong(), getGameTime(level) + overheatTicks);
    }

    static boolean isActive(ServerLevel level, BlockPos analyser, AnalyserData data) {
        return getGameTime(level) < data.overheatedUntil.getOrDefault(analyser.asLong(), 0L);
    }

    static void showError(ServerLevel level, BlockPos analyser, AnalyserData data) {
        data.errorUntil.put(analyser.asLong(), getGameTime(level) + ERROR_TICKS);
        updateError(level, analyser, data);
    }

    static void endFinished(ServerLevel level, long now) {
        AnalyserData data = AnalyserData.get(level);
        data.overheatedUntil.entrySet().removeIf(entry -> {
            BlockPos analyser = BlockPos.of(entry.getKey());
            if (!level.isLoaded(analyser)) return false;
            boolean cooled = now >= entry.getValue();
            if (cooled) {
                data.setDirty();
                ItemAnalyser.refreshScreen(level, analyser);
            }
            updateError(level, analyser, data);
            return cooled;
        });
    }

    static void clearOldErrors(ServerLevel level, long now) {
        AnalyserData data = AnalyserData.get(level);
        data.errorUntil.entrySet().removeIf(entry -> {
            BlockPos analyser = BlockPos.of(entry.getKey());
            if (now < entry.getValue() || !level.isLoaded(analyser)) return false;
            updateError(level, analyser, data);
            return true;
        });
    }

    static void spawnSmoke(ServerLevel level, long now) {
        AnalyserData.get(level).overheatedUntil.forEach((key, cooledAt) -> {
            BlockPos monitor = BlockPos.of(key).above();
            if (now >= cooledAt || !level.isLoaded(monitor)) return;
            BlockState state = level.getBlockState(monitor);
            if (!ItemAnalyser.isMonitor(state) && !state.is(CobblemonBlocks.DAMAGED_MONITOR)) return;
            double x = monitor.getX() + 0.5 + (level.getRandom().nextDouble() - 0.5) * SMOKE_SPREAD;
            double z = monitor.getZ() + 0.5 + (level.getRandom().nextDouble() - 0.5) * SMOKE_SPREAD;
            level.sendParticles(ParticleTypes.SMOKE, x, monitor.getY() + 1.02, z, 0, 0, 1, 0, SMOKE_RISE);
        });
    }

    private static void updateError(ServerLevel level, BlockPos analyser, AnalyserData data) {
        BlockPos monitor = analyser.above();
        long now = getGameTime(level);
        long ticksLeft = data.overheatedUntil.getOrDefault(analyser.asLong(), 0L) - now;
        boolean showsError = ticksLeft > 0 && now < data.errorUntil.getOrDefault(analyser.asLong(), 0L);
        BlockState state = level.getBlockState(monitor);
        boolean hasMachine = ItemAnalyser.isMonitor(state) && ItemAnalyser.isAnalyser(level, analyser);
        if (!showsError || !hasMachine || ItemAnalyser.isRunning(level, monitor)) {
            AnalyserDisplays.removeError(level, monitor);
        } else {
            AnalyserDisplays.showError(level, monitor, state.getValue(ItemAnalyser.FACING).getOpposite(), ticksLeft);
        }
    }

    private static long getGameTime(ServerLevel level) {
        return level.getServer().overworld().getGameTime();
    }
}
