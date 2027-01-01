package dev.hyperspacewormholes.wormholes.ride;

import dev.hyperspacewormholes.hyperspace.Hyperspace;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import org.jetbrains.annotations.Nullable;

public final class UltraNoBuilding {
    public static void register() {
        NeoForge.EVENT_BUS.addListener((PlayerInteractEvent.LeftClickBlock event) -> {
            if (blocksBuilding(event.getEntity(), event.getLevel())) event.setCanceled(true);
        });
        NeoForge.EVENT_BUS.addListener((BlockEvent.BreakEvent event) -> {
            if (blocksBuilding(event.getPlayer(), (Level) event.getLevel())) event.setCanceled(true);
        });
    }

    public static boolean blocksBuilding(@Nullable Player player, Level level) {
        return level.dimension() == Hyperspace.HYPERSPACE || blocksInUltraSpace(player, level);
    }

    public static boolean blocksInUltraSpace(@Nullable Player player, Level level) {
        return UltraDimensions.isUltra(level) && !UltraWorlds.allowsBuilding(level) && (player == null || !player.isCreative());
    }
}
