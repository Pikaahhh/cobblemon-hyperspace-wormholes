package dev.hyperspacewormholes.hyperspace;

import com.cobblemon.mod.common.pokemon.helditem.CobblemonHeldItemManager;
import java.util.*;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.*;

public class ModItems {
    public static final Item DISTORTION_SPLICER = register("distortion_splicer", new DistortionSplicer(new Item.Properties()));
    public static final DonutItem DONUT = register("donut", new DonutItem());
    public static final Item HOOPA_PORTAL = register("hoopa_portal", new Item(new Item.Properties().stacksTo(1)));
    public static final Item HOOPA_PORTAL_CLOSED = register("hoopa_portal_closed", new Item(new Item.Properties().stacksTo(1)));
    public static final Item HOOPA_THROWN_RING = register("hoopa_thrown_ring", new Item(new Item.Properties().stacksTo(1)));
    public static final Map<String, Item> HYPERSPACE_BERRIES = new LinkedHashMap<>();

    static {
        DonutBerries.TYPE_BERRIES.forEach((type, berry) -> {
            Item item = register("hyperspace_" + berry, new Item(new Item.Properties().rarity(Rarity.UNCOMMON)));
            HYPERSPACE_BERRIES.put(type, item);
            CobblemonHeldItemManager.INSTANCE.registerRemap(item, berry.replace("_", ""));
        });
    }

    public static void register() {
        Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, Hyperspace.id("hyperspace"), FabricItemGroup.builder()
                .title(Component.translatable("itemGroup.hyperspace_wormholes.hyperspace"))
                .icon(() -> new ItemStack(DISTORTION_SPLICER))
                .displayItems((params, output) -> {
                    output.accept(DISTORTION_SPLICER);
                    output.accept(DONUT);
                    HYPERSPACE_BERRIES.values().forEach(output::accept);
                }).build());
    }

    private static <T extends Item> T register(String name, T item) {
        return Registry.register(BuiltInRegistries.ITEM, Hyperspace.id(name), item);
    }
}
