package dev.hyperspacewormholes.wormholes.ride;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import org.jetbrains.annotations.Nullable;

/**
 * No breaking or placing blocks in Ultra Space, except in creative. Doors, Pokemon, Poke Balls and boats still
 * work.
 */
public final class UltraNoBuilding {
    private UltraNoBuilding() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener((PlayerInteractEvent.LeftClickBlock event) -> {
            if (blocks(event.getEntity(), event.getLevel())) event.setCanceled(true);
        });
        NeoForge.EVENT_BUS.addListener((BlockEvent.BreakEvent event) -> {
            if (blocks(event.getPlayer(), (Level) event.getLevel())) event.setCanceled(true);
        });
    }

    public static boolean blocks(@Nullable Player player, Level level) {
        return UltraDimensions.isUltra(level) && (player == null || !player.isCreative());
    }
}
