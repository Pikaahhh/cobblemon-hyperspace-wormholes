package dev.hyperspacewormholes.hyperspace;

import com.google.common.collect.ImmutableMap;
import java.util.*;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;

public class DonutItem extends Item {
    // donut.json picks its models by number and has to be in the same order
    private static final List<String> ICINGS = List.of("plain",
            "orangey", "pink", "lime", "green", "violet", "blue", "skyblue", "aqua", "deep_blue",
            "inverted_orangey", "inverted_pink", "inverted_lime", "inverted_green", "inverted_violet", "inverted_blue",
            "inverted_skyblue", "inverted_aqua", "inverted_deep_blue",
            "meringue", "curry", "jam", "chocolate", "cream", "rainbow");

    private static final Map<String, Integer> SPRINKLE_COLOURS = ImmutableMap.of(
            "minecraft:diamond", 0x4AEDD9,
            "minecraft:emerald", 0x17DD62,
            "minecraft:gold_ingot", 0xFDF55F,
            "minecraft:iron_ingot", 0xE0E0E0,
            "minecraft:copper_ingot", 0xE77C56);

    public DonutItem() {
        super(new Properties());
    }

    public static int getIcing(ItemStack stack) {
        return ICINGS.indexOf(DonutBoosts.getKind(DonutBoosts.getIngredients(stack)));
    }

    public static int getSprinkleColour(ItemStack stack) {
        List<String> ids = DonutBoosts.getIngredients(stack);
        for (Map.Entry<String, Integer> sprinkle : SPRINKLE_COLOURS.entrySet()) {
            if (ids.contains(sprinkle.getKey())) return sprinkle.getValue();
        }
        return -1;
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return DonutBoosts.getIngredients(stack).contains(DonutBoosts.APPLE) || super.isFoil(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        DonutTooltips.addDonutTooltip(stack, tooltip);
    }

    @Override
    public Component getName(ItemStack stack) {
        List<String> ids = DonutBoosts.getIngredients(stack);
        String flavourKind = DonutBoosts.getKind(ids);
        MutableComponent name = Component.translatable(getDescriptionId());
        if (!flavourKind.equals("plain")) {
            String berry = ids.stream().filter(DonutBerries::isBerry)
                    .max(Comparator.comparingInt(id -> Collections.frequency(ids, id))).get();
            name = Component.translatable(getDescriptionId() + "." + flavourKind,
                    Component.translatable(BuiltInRegistries.ITEM.get(ResourceLocation.parse(berry)).getDescriptionId()));
        }
        int stars = DonutBoosts.getStars(stack);
        if (stars == 0) return name;
        return name.append(Component.literal(" " + DonutBoosts.getStarText(stars)).withStyle(ChatFormatting.GOLD));
    }
}
