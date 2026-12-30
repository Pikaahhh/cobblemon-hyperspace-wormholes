package dev.hyperspacewormholes.wormholes.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import dev.hyperspacewormholes.wormholes.ride.UltraZones;
import dev.hyperspacewormholes.wormholes.world.ZoneRocksFeature;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.WorldGenLevel;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(PlacedFeature.class)
public class WildsOnlyZoneMixin {
    @Inject(method = "placeWithBiomeCheck", at = @At("HEAD"), cancellable = true)
    private void hyperspace_wormholes$onlyZone(CallbackInfoReturnable<Boolean> cir,
                                               @Local(argsOnly = true) WorldGenLevel level) {
        if (!UltraZones.ZONE_ONLY.contains(level.getLevel().dimension())) return;
        Feature<?> feature = ((PlacedFeature) (Object) this).feature().value().feature();
        if (!(feature instanceof ZoneRocksFeature)) cir.setReturnValue(false);
    }
}
