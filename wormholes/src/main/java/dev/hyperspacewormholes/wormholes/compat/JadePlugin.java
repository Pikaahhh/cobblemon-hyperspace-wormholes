package dev.hyperspacewormholes.wormholes.compat;

import dev.hyperspacewormholes.wormholes.Wormholes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaPlugin;
import snownee.jade.api.WailaPlugin;

import java.lang.reflect.Method;

/**
 * Hides Jade's tooltip on our blocks that have no item, as players aren't meant to have them. hideTarget is
 * called by reflection, so Jade isn't needed to build or run.
 */
@WailaPlugin
public final class JadePlugin implements IWailaPlugin {
    @Override
    public void registerClient(IWailaClientRegistration registration) {
        try {
            Method hide = registration.getClass().getMethod("hideTarget", Block.class);
            int hidden = 0;
            for (Block block : BuiltInRegistries.BLOCK) {
                if (!BuiltInRegistries.BLOCK.getKey(block).getNamespace().equals(Wormholes.MOD_ID) || block.asItem() != Items.AIR) continue;
                hide.invoke(registration, block);
                hidden++;
            }
            Wormholes.LOGGER.debug("Jade: no tooltip for {} Ultra-world-only blocks", hidden);
        } catch (ReflectiveOperationException | RuntimeException e) {
            Wormholes.LOGGER.warn("Couldn't hide the Ultra worlds' own blocks from Jade", e);
        }
    }
}
