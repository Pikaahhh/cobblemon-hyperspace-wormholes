package dev.hyperspacewormholes.hyperspace;

import com.cobblemon.mod.common.api.pokemon.PokemonSpecies;
import com.cobblemon.mod.common.pokemon.Species;
import java.text.NumberFormat;
import java.util.*;
import java.util.stream.IntStream;
import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.*;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

public class DonutTooltips {
    public static @Nullable List<Component> getBerryTooltip(String id) {
        if (!DonutBerries.isBerry(id)) return null;
        int[] values = DonutBerries.getFlavours(List.of(id));
        int score = IntStream.of(values).sum();
        List<Component> lines = new ArrayList<>();
        lines.add(createLine("berry.header", ChatFormatting.BLUE));
        lines.add(createLine("berry.calories", ChatFormatting.GRAY, DonutBerries.getCalories(id)));
        if (score > 0) lines.add(createLine("berry.score", ChatFormatting.GRAY, score));
        if (DonutFlavour.SWEET.getFrom(values) > 0) lines.add(createLine("berry.sweet", ChatFormatting.LIGHT_PURPLE));
        if (DonutFlavour.SOUR.getFrom(values) > 0) lines.add(createLine("berry.sour", ChatFormatting.LIGHT_PURPLE));
        if (DonutFlavour.DRY.getFrom(values) > 0) lines.add(createLine("berry.dry", ChatFormatting.LIGHT_PURPLE));
        return lines;
    }

    public static void addDonutTooltip(ItemStack stack, List<Component> tooltip) {
        tooltip.add(createLine("ring.calories", ChatFormatting.GRAY, DonutBoosts.getCalories(stack)));
        // Servers don't know if you're holding shift and always get the short one
        if (FabricLoader.getInstance().getEnvironmentType() != EnvType.CLIENT || !Screen.hasShiftDown()) {
            tooltip.add(createLine("ring.more", ChatFormatting.DARK_GRAY));
            return;
        }

        List<String> ids = DonutBoosts.getIngredients(stack);
        addFlavours(tooltip, DonutBerries.getFlavours(ids));

        List<Component> powers = new ArrayList<>();
        addPower(powers, "Sparkling Power", DonutBoosts.getSparklingPower(ids));
        addPower(powers, "Alpha Power", DonutBoosts.getAlphaPower(ids));
        DonutPowers.of(ids).addToTooltip(powers);
        if (!powers.isEmpty()) tooltip.add(createLine("donut.powers", ChatFormatting.GRAY));
        tooltip.addAll(powers);

        List<String> modifiers = getModifiers(stack);
        if (modifiers.isEmpty()) return;
        tooltip.add(createLine("ring.modifiers", ChatFormatting.GRAY)
                .append(Component.literal(String.join(", ", modifiers)).withStyle(ChatFormatting.LIGHT_PURPLE)));
    }

    private static void addFlavours(List<Component> tooltip, int[] values) {
        int score = IntStream.of(values).sum();
        if (score <= 0) return;
        List<String> parts = new ArrayList<>();
        for (DonutFlavour flavour : DonutFlavour.values()) {
            int value = flavour.getFrom(values);
            if (value > 0) parts.add(flavour.displayName + " " + value);
        }
        tooltip.add(createLine("donut.flavor", ChatFormatting.GRAY, score, String.join(", ", parts)));
    }

    private static List<String> getModifiers(ItemStack stack) {
        List<String> modifiers = new ArrayList<>();
        addMultiplier(modifiers, DonutBoosts.getShinyRolls(stack), "Shiny Chance");
        addMultiplier(modifiers, Math.round(DonutBoosts.getAlphaChance(stack) / DonutBoosts.ALPHA_CHANCE), "Alpha Chance");
        addChance(modifiers, DonutBoosts.getLegendaryShinyChance(stack), "Shiny Legendary");
        addChance(modifiers, DonutBoosts.getLegendaryAlphaChance(stack), "Alpha Legendary");
        String legendary = DonutBoosts.getLegendary(stack);
        if (legendary != null) modifiers.add("Guaranteed " + getLegendaryName(legendary));
        String mega = DonutBoosts.getMega(stack);
        if (mega != null) modifiers.add("Guaranteed " + getMegaName(mega));
        return modifiers;
    }

    static void addPower(List<Component> lines, String name, int level) {
        if (level > 0) lines.add(Component.literal(" • " + name + " Lv. " + level).withStyle(ChatFormatting.LIGHT_PURPLE));
    }

    private static void addMultiplier(List<String> modifiers, int times, String name) {
        if (times > 1) modifiers.add(NumberFormat.getIntegerInstance(Locale.US).format(times) + "x " + name);
    }

    private static void addChance(List<String> modifiers, float chance, String name) {
        if (chance > 0) modifiers.add(chance >= 1 ? name : Math.round(chance * 100) + "% " + name);
    }

    private static String getLegendaryName(String legendary) {
        if (DonutBoosts.RANDOM.equals(legendary)) return "Legendary";
        Species species = PokemonSpecies.getByName(legendary);
        if (species == null) return "Legendary";
        return species.getTranslatedName().getString();
    }

    private static String getMegaName(String mega) {
        if (DonutBoosts.RANDOM.equals(mega)) return "Mega";
        List<MegaForm> forms = MegaForm.find(mega);
        if (forms.isEmpty()) return "Mega";

        String name = "Mega " + forms.getFirst().species().getTranslatedName().getString();
        String aspect = forms.getFirst().aspect();
        if (forms.size() > 1 || aspect.equals("mega")) return name;
        return name + " " + aspect.substring("mega_".length()).toUpperCase(Locale.ROOT);
    }

    private static MutableComponent createLine(String key, ChatFormatting colour, Object... args) {
        return Component.translatable("tooltip.hyperspace_wormholes." + key, args).withStyle(colour);
    }
}
