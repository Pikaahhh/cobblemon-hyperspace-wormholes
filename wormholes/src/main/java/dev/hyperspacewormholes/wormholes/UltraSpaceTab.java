package dev.hyperspacewormholes.wormholes;

import dev.hyperspacewormholes.wormholes.ride.ItemAnalyser;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;

public final class UltraSpaceTab {
    public static void register() {
        Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, Wormholes.id("ultra_space"), FabricItemGroup.builder()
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
