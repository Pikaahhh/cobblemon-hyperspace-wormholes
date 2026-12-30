package dev.hyperspacewormholes.wormholes.ride;

import dev.hyperspacewormholes.wormholes.Wormholes;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;

public final class RunCooldown {
    private static long getLength(MinecraftServer server) {
        return server.getGameRules().getInt(Wormholes.WORMHOLE_COOLDOWN) * 20L;
    }

    static void start(ServerPlayer player) {
        player.setData(Wormholes.NEXT_RUN, player.serverLevel().getGameTime() + getLength(player.server));
    }

    public static void clear(ServerPlayer player) {
        player.removeData(Wormholes.NEXT_RUN);
    }

    private static long getTicksLeft(ServerPlayer player) {
        long left = player.getExistingData(Wormholes.NEXT_RUN).orElse(0L) - player.serverLevel().getGameTime();
        return Mth.clamp(left, 0, getLength(player.server));
    }

    static boolean warnIfActive(ServerPlayer player) {
        long seconds = (getTicksLeft(player) + 19) / 20;
        if (seconds <= 0) return false;
        String time = seconds + "s";
        if (seconds >= 60) time = String.format("%dm %02ds", seconds / 60, seconds % 60);
        player.displayClientMessage(Component.translatable("hyperspace_wormholes.msg.run_cooldown", time)
                .withStyle(ChatFormatting.RED), true);
        return true;
    }
}
