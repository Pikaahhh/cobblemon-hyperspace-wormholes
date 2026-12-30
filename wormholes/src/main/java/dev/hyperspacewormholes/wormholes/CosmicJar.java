package dev.hyperspacewormholes.wormholes;

import com.mojang.serialization.Codec;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.*;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.*;

public final class CosmicJar extends Item {
    public static final int CAPACITY = 4;
    private static final double CHARGE_CHANCE = 0.1;
    public static final DataComponentType<Integer> ENERGY = Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE,
            Wormholes.id("cosmic_energy"), DataComponentType.<Integer>builder().persistent(Codec.intRange(0, CAPACITY))
                    .networkSynchronized(ByteBufCodecs.VAR_INT).build());
    public static final CosmicJar ITEM = Registry.register(BuiltInRegistries.ITEM, Wormholes.id("cosmic_jar"),
            new CosmicJar(new Properties().stacksTo(1).rarity(Rarity.UNCOMMON)));

    private CosmicJar(Properties properties) {
        super(properties);
    }

    public static void register() {}

    public static ItemStack createFull() {
        ItemStack stack = new ItemStack(ITEM);
        stack.set(ENERGY, CAPACITY);
        return stack;
    }

    public static int getEnergy(ItemStack stack) {
        return stack.is(ITEM) ? stack.getOrDefault(ENERGY, 0) : 0;
    }

    public static boolean isFull(ItemStack stack) {
        return getEnergy(stack) >= CAPACITY;
    }

    public static void maybeCharge(ServerPlayer player) {
        if (player.getRandom().nextDouble() >= CHARGE_CHANCE) return;
        Inventory inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (!stack.is(ITEM) || isFull(stack)) continue;
            int energy = getEnergy(stack) + 1;
            stack.set(ENERGY, energy);
            WormholesAdvancements.onJarCharged(player);

            String message = "hyperspace_wormholes.jar." + (isFull(stack) ? "full" : "charged");
            player.displayClientMessage(Component.translatable(message, energy, CAPACITY).withStyle(ChatFormatting.LIGHT_PURPLE), true);
            player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1f, 0.8f + energy * 0.15f);
            return;
        }
    }

    @Override
    public Component getName(ItemStack stack) {
        if (getEnergy(stack) <= 0) return Component.translatable("item.hyperspace_wormholes.cosmic_jar.empty");
        if (isFull(stack)) return Component.translatable("item.hyperspace_wormholes.cosmic_jar.full");
        return super.getName(stack);
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return isFull(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.hyperspace_wormholes.cosmic_jar.energy", getEnergy(stack), CAPACITY)
                .withStyle(ChatFormatting.LIGHT_PURPLE));
    }
}
