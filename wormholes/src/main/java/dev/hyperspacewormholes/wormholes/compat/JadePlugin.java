package dev.hyperspacewormholes.wormholes.compat;

import dev.hyperspacewormholes.wormholes.Wormholes;
import java.lang.reflect.Method;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import snownee.jade.api.*;

public final class JadePlugin implements IWailaPlugin {
    @Override
    public void registerClient(IWailaClientRegistration registration) {
        try {
            // By name because src/jadeApi only has empty versions of Jade's classes
            Method hide = registration.getClass().getMethod("hideTarget", Block.class);
            for (Block block : BuiltInRegistries.BLOCK) {
                boolean fromMod = BuiltInRegistries.BLOCK.getKey(block).getNamespace().equals(Wormholes.MOD_ID);
                if (fromMod && block.asItem() == Items.AIR) hide.invoke(registration, block);
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            Wormholes.LOGGER.warn("Couldn't hide the Ultra worlds' own blocks from Jade", e);
        }
    }
}
