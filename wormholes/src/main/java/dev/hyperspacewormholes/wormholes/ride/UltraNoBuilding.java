package dev.hyperspacewormholes.wormholes.ride;

import dev.hyperspacewormholes.hyperspace.Hyperspace;
import net.fabricmc.fabric.api.event.player.*;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

public final class UltraNoBuilding {
    public static void register() {
        AttackBlockCallback.EVENT.register((player, level, hand, pos, direction) ->
                blocksBuilding(player, level) ? InteractionResult.FAIL : InteractionResult.PASS);
        PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, blockEntity) -> !blocksBuilding(player, level));
    }

    public static boolean blocksBuilding(@Nullable Player player, Level level) {
        return level.dimension() == Hyperspace.HYPERSPACE || blocksInUltraSpace(player, level);
    }

    public static boolean blocksInUltraSpace(@Nullable Player player, Level level) {
        return UltraDimensions.isUltra(level) && !UltraWorlds.allowsBuilding(level) && (player == null || !player.isCreative());
    }
}
