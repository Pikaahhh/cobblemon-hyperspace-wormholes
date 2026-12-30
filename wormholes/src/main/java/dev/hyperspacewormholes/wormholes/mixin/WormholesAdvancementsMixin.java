package dev.hyperspacewormholes.wormholes.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.*;
import dev.hyperspacewormholes.wormholes.WormholesAdvancements;
import java.util.function.Predicate;
import net.minecraft.advancements.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.*;
import net.minecraft.server.advancements.AdvancementVisibilityEvaluator;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerAdvancements.class)
public class WormholesAdvancementsMixin {
    @Shadow private void markForVisibilityUpdate(AdvancementHolder advancement) {}

    @Inject(method = "load", at = @At("TAIL"))
    private void hyperspace_wormholes$showWormholesRoot(ServerAdvancementManager manager, CallbackInfo ci) {
        for (ResourceLocation tab : WormholesAdvancements.TABS) {
            AdvancementHolder root = manager.get(tab);
            if (root != null) markForVisibilityUpdate(root);
        }
    }

    @WrapOperation(method = "updateTreeVisibility", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/advancements/AdvancementVisibilityEvaluator;evaluateVisibility(Lnet/minecraft/advancements/AdvancementNode;Ljava/util/function/Predicate;Lnet/minecraft/server/advancements/AdvancementVisibilityEvaluator$Output;)V"))
    private void hyperspace_wormholes$wormholesTabVisibility(AdvancementNode root, Predicate<AdvancementNode> isDone,
                                                             AdvancementVisibilityEvaluator.Output output,
                                                             Operation<Void> original) {
        if (WormholesAdvancements.TABS.contains(root.holder().id())) {
            WormholesAdvancements.updateVisibility(root, isDone, output);
        } else {
            original.call(root, isDone, output);
        }
    }
}
