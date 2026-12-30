package dev.hyperspacewormholes.wormholes;

import dev.hyperspacewormholes.wormholes.ride.ItemAnalyser;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;

public final class UltraSpaceTab {
    static void register() {
        Wormholes.TABS.register("ultra_space", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.hyperspace_wormholes.ultra_space")).icon(CosmicJar::createFull)
                .displayItems((params, output) -> {
                    output.accept(CosmicJar.ITEM);
                    output.accept(CosmicJar.createFull());
                    output.accept(LuminescentIce.ITEM);
                    output.accept(ItemAnalyser.ERROR_SCREEN);
                    output.accept(UltraBarrier.ITEM);
                }).build());
    }
}
