package dev.hyperspacewormholes.wormholes.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.hyperspacewormholes.wormholes.ride.*;
import java.util.function.Predicate;
import java.util.List;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.*;

@Mixin(Level.class)
public abstract class LevelMixin implements LevelTimeAccess {
    @Shadow public abstract long getDayTime();

    @ModifyReturnValue(method = "getDayTime", at = @At("RETURN"))
    private long hyperspace_wormholes$fixedTime(long time) {
        return UltraWorlds.getTime((Level) (Object) this, time);
    }

    // The sky skips getDayTime and reads the level data itself
    @Override
    public long dayTime() {
        return getDayTime();
    }

    @Inject(method = "getRainLevel", at = @At("HEAD"), cancellable = true)
    private void hyperspace_wormholes$neverRaining(CallbackInfoReturnable<Float> cir) {
        Level level = (Level) (Object) this;
        if (UltraPlantLightning.isUltraPlant(level) || !UltraWorlds.hasWeather(level)) cir.setReturnValue(0f);
    }

    @Inject(method = "getThunderLevel", at = @At("HEAD"), cancellable = true)
    private void hyperspace_wormholes$alwaysThundering(CallbackInfoReturnable<Float> cir) {
        if (UltraPlantLightning.isUltraPlant((Level) (Object) this)) cir.setReturnValue(1f);
    }

    @Inject(method = "isThundering", at = @At("HEAD"), cancellable = true)
    private void hyperspace_wormholes$noRealLightning(CallbackInfoReturnable<Boolean> cir) {
        Level level = (Level) (Object) this;
        if (!level.isClientSide && UltraPlantLightning.isUltraPlant(level)) cir.setReturnValue(false);
    }

    @Inject(method = "getEntities(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;)Ljava/util/List;", at = @At("RETURN"), cancellable = true)
    private void hyperspace_wormholes$without(CallbackInfoReturnable<List<Entity>> cir, @Local(argsOnly = true) Entity viewer) {
        List<Entity> found = cir.getReturnValue();
        List<Entity> kept = OwnEncounters.filterHidden(viewer, found);
        if (kept != found) cir.setReturnValue(kept);
    }
}
