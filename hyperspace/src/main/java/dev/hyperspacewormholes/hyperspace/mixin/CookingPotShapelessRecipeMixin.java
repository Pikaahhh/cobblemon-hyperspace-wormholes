package dev.hyperspacewormholes.hyperspace.mixin;

import com.cobblemon.mod.common.item.crafting.CookingPotShapelessRecipe;
import dev.hyperspacewormholes.hyperspace.*;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = CookingPotShapelessRecipe.class, remap = false)
public abstract class CookingPotShapelessRecipeMixin {
    @Inject(method = "matches", at = @At("HEAD"), cancellable = true)
    private void hyperspace_wormholes$plainDonutsOnly(CraftingInput input, Level level, CallbackInfoReturnable<Boolean> cir) {
        boolean filled = input.items().stream().anyMatch(stack -> stack.is(ModItems.DONUT) && !DonutBoosts.getIngredients(stack).isEmpty());
        if (filled) cir.setReturnValue(false);
    }

    @Inject(method = "assemble", at = @At("RETURN"))
    private void hyperspace_wormholes$keepGridBerries(CraftingInput input, HolderLookup.Provider registries,
            CallbackInfoReturnable<ItemStack> cir) {
        if (!cir.getReturnValue().is(ModItems.DONUT)) return;
        DonutBoosts.addGridBerries(cir.getReturnValue(), input.items().stream()
                .map(stack -> BuiltInRegistries.ITEM.getKey(stack.getItem()).toString()).filter(DonutBerries::isBerry).toList());
    }
}
