package dev.hyperspacewormholes;

import dev.hyperspacewormholes.hyperspace.Hyperspace;
import dev.hyperspacewormholes.usum.MoveFx;
import dev.hyperspacewormholes.usum.battle.BattleSpacing;
import dev.hyperspacewormholes.wormholes.*;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;

@Mod(Wormholes.MOD_ID)
public final class HyperspaceWormholes {
    public HyperspaceWormholes(IEventBus modBus, ModContainer container, Dist dist) {
        if (!UltraBeastProviders.checkInstalled(container)) return;
        modBus.addListener(Packets::register);
        Hyperspace.init(modBus);
        Wormholes.init(modBus, container);
        MoveFx.init(modBus);
        BattleSpacing.init(modBus);
        if (dist.isClient()) HyperspaceWormholesClient.init(modBus, container);
    }
}
