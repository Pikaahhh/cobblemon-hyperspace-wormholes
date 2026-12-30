package dev.hyperspacewormholes.hyperspace;

import com.cobblemon.mod.common.pokemon.helditem.CobblemonHeldItemManager;
import java.util.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.*;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.*;

public class ModItems {
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Hyperspace.MOD_ID);
    private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, Hyperspace.MOD_ID);
    public static final DeferredItem<Item> DISTORTION_SPLICER = ITEMS.register("distortion_splicer",
            () -> new DistortionSplicer(new Item.Properties()));
    public static final DeferredItem<DonutItem> DONUT = ITEMS.register("donut", () -> new DonutItem());
    public static final DeferredItem<Item> HOOPA_PORTAL = registerRing("hoopa_portal");
    public static final DeferredItem<Item> HOOPA_PORTAL_CLOSED = registerRing("hoopa_portal_closed");
    public static final DeferredItem<Item> HOOPA_THROWN_RING = registerRing("hoopa_thrown_ring");
    public static final Map<String, Item> HYPERSPACE_BERRIES = new LinkedHashMap<>();

    static {
        DonutBerries.TYPE_BERRIES.forEach((type, berry) -> ITEMS.register("hyperspace_" + berry, () -> {
            Item item = new Item(new Item.Properties().rarity(Rarity.UNCOMMON));
            HYPERSPACE_BERRIES.put(type, item);
            CobblemonHeldItemManager.INSTANCE.registerRemap(item, berry.replace("_", ""));
            return item;
        }));
    }

    public static void register(IEventBus modBus) {
        TABS.register("hyperspace", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.hyperspace_wormholes.hyperspace"))
                .icon(() -> new ItemStack(DISTORTION_SPLICER.get()))
                .displayItems((params, output) -> {
                    output.accept(DISTORTION_SPLICER);
                    output.accept(DONUT);
                    HYPERSPACE_BERRIES.values().forEach(output::accept);
                }).build());
        ITEMS.register(modBus);
        TABS.register(modBus);
    }

    private static DeferredItem<Item> registerRing(String name) {
        return ITEMS.registerSimpleItem(name, new Item.Properties().stacksTo(1));
    }
}
