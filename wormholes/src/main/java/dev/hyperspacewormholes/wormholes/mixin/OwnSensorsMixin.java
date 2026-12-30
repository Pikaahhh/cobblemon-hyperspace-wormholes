package dev.hyperspacewormholes.wormholes.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.hyperspacewormholes.wormholes.ride.OwnEncounters;
import java.util.List;
import net.minecraft.world.entity.ai.sensing.*;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.Mixin;

@Mixin({NearestLivingEntitySensor.class, PlayerSensor.class})
public abstract class OwnSensorsMixin {
    @ModifyExpressionValue(method = "doTick", at = {@At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;getEntitiesOfClass(Ljava/lang/Class;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;)Ljava/util/List;"),
            @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerLevel;players()Ljava/util/List;")})
    private List<LivingEntity> hyperspace_wormholes$without(List<LivingEntity> found, @Local(argsOnly = true) LivingEntity body) {
        return OwnEncounters.filterHidden(body, found);
    }
}
