package dev.hyperspacewormholes.wormholes.mixin;

import com.cobblemon.mod.common.api.riding.behaviour.*;
import com.cobblemon.mod.common.api.riding.RidingStyle;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import dev.hyperspacewormholes.wormholes.ride.*;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = RidingController.class, remap = false)
public abstract class RidingTakeOffMixin {
    @Shadow @Final private PokemonEntity entity;
    @Shadow private ActiveRidingContext context;

    @Inject(method = "checkForNewTransition", at = @At("HEAD"), cancellable = true)
    private void hyperspace_wormholes$startFlyingInMidAir(LivingEntity driver, CallbackInfoReturnable<RidingStyle> cir) {
        if (context != null || driver == null || UltraWarpRules.isPinned(entity)) return;
        if (UltraZones.isNoFlyArea(entity.level(), entity.getX(), entity.getZ())) return;
        if (entity.onGround() || entity.isInWater() || entity.isInLava()) return;
        if (Mounts.isAllowedMount(entity.getPokemon()) && Mounts.canFly(entity.getPokemon())) {
            cir.setReturnValue(RidingStyle.AIR);
        }
    }

    @Inject(method = "canTransitionToAir", at = @At("HEAD"), cancellable = true)
    private void hyperspace_wormholes$noTakingOff(CallbackInfoReturnable<Boolean> cir) {
        if (UltraZones.isNoFlyArea(entity.level(), entity.getX(), entity.getZ())) cir.setReturnValue(false);
    }
}
