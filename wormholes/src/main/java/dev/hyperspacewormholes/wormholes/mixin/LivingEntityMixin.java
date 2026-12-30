package dev.hyperspacewormholes.wormholes.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.hyperspacewormholes.wormholes.ride.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.fluids.FluidType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
    @ModifyExpressionValue(method = "aiStep",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;isAffectedByFluids()Z"))
    private boolean hyperspace_wormholes$readJump(boolean affected) {
        return affected || hyperspace_wormholes$onSeaFloor();
    }

    @ModifyExpressionValue(method = "aiStep", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;isInWater()Z"))
    private boolean hyperspace_wormholes$jumpFromGround(boolean inWater) {
        return inWater && !hyperspace_wormholes$onSeaFloor();
    }

    @ModifyExpressionValue(method = "aiStep",
            at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;getMaxHeightFluidType()Lnet/neoforged/neoforge/fluids/FluidType;"))
    private FluidType hyperspace_wormholes$noSwimUp(FluidType fluid) {
        if (hyperspace_wormholes$onSeaFloor()) return NeoForgeMod.EMPTY_TYPE.value();
        return fluid;
    }

    private boolean hyperspace_wormholes$onSeaFloor() {
        return (Object) this instanceof Player player && UltraWarpRules.isUnderwater(player);
    }

    @Inject(method = "knockback(DDD)V", at = @At("HEAD"), cancellable = true)
    private void hyperspace_wormholes$noKnockback(CallbackInfo ci) {
        if (WormholeDestinations.staysPut((LivingEntity) (Object) this)) ci.cancel();
    }

    @Inject(method = "isInvulnerableTo", at = @At("HEAD"), cancellable = true)
    private void hyperspace_wormholes$unhurt(DamageSource source, CallbackInfoReturnable<Boolean> cir) {
        if (OwnEncounters.ignoresDamage((LivingEntity) (Object) this, source)) cir.setReturnValue(true);
    }

    @Inject(method = "hasLineOfSight(Lnet/minecraft/world/entity/Entity;)Z", at = @At("HEAD"), cancellable = true)
    private void hyperspace_wormholes$unseen(Entity other, CallbackInfoReturnable<Boolean> cir) {
        if (OwnEncounters.cannotInteract((LivingEntity) (Object) this, other)) cir.setReturnValue(false);
    }

    @Inject(method = "addEffect(Lnet/minecraft/world/effect/MobEffectInstance;Lnet/minecraft/world/entity/Entity;)Z",
            at = @At("HEAD"), cancellable = true)
    private void hyperspace_wormholes$unaffected(MobEffectInstance effect, Entity source,
                                                 CallbackInfoReturnable<Boolean> cir) {
        if (OwnEncounters.cannotInteract((LivingEntity) (Object) this, source)) cir.setReturnValue(false);
    }
}
