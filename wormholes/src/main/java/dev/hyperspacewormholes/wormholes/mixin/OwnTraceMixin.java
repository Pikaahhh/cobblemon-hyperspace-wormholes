package dev.hyperspacewormholes.wormholes.mixin;

import com.cobblemon.mod.common.util.PlayerExtensionsKt;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.hyperspacewormholes.wormholes.ride.OwnEncounters;
import java.util.List;
import net.minecraft.world.entity.*;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value = PlayerExtensionsKt.class, remap = false)
public abstract class OwnTraceMixin {
    @ModifyExpressionValue(method = "traceEntityCollision*", at = @At(value = "INVOKE", remap = true,
            target = "Lnet/minecraft/world/level/Level;getEntities(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;)Ljava/util/List;"))
    private static List<Entity> hyperspace_wormholes$without(List<Entity> found, @Local(argsOnly = true) LivingEntity viewer) {
        return OwnEncounters.filterHidden(viewer, found);
    }
}
