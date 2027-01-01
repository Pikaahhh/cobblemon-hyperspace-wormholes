package dev.hyperspacewormholes.wormholes.mixin;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.cobblemon.mod.common.entity.PoseType;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.hyperspacewormholes.wormholes.ride.*;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(PokemonEntity.class)
public abstract class PokemonEntityMixin {
    @Inject(method = "getDimensions", at = @At("HEAD"), cancellable = true)
    private void hyperspace_wormholes$craterBody(CallbackInfoReturnable<EntityDimensions> cir) {
        EntityDimensions body = CraterGiants.getBodySize((PokemonEntity) (Object) this);
        if (body != null) cir.setReturnValue(body);
    }

    @Inject(method = "onSyncedDataUpdated(Lnet/minecraft/network/syncher/EntityDataAccessor;)V", at = @At("TAIL"))
    private void hyperspace_wormholes$craterBodyAgain(EntityDataAccessor<?> data, CallbackInfo ci) {
        PokemonEntity self = (PokemonEntity) (Object) this;
        if (data.equals(PokemonEntity.getASPECTS()) && CraterGiants.hasGiantAspect(self)) self.refreshDimensions();
    }

    @Inject(method = {"move", "travel"}, at = @At("HEAD"), cancellable = true, require = 2)
    private void hyperspace_wormholes$pin(CallbackInfo ci) {
        PokemonEntity self = (PokemonEntity) (Object) this;
        if (UltraWarpRules.isPinned(self) || NecrozmaFight.isBoss(self)) ci.cancel();
    }

    @ModifyVariable(method = "move", at = @At("HEAD"), argsOnly = true)
    private Vec3 hyperspace_wormholes$straightUpAndDown(Vec3 movement) {
        if (WormholeDestinations.staysPut((PokemonEntity) (Object) this)) return new Vec3(0, movement.y, 0);
        return movement;
    }

    @Inject(method = "getCurrentPoseType", at = @At("HEAD"), cancellable = true, remap = false)
    private void hyperspace_wormholes$pose(CallbackInfoReturnable<PoseType> cir) {
        PokemonEntity self = (PokemonEntity) (Object) this;
        if (UltraWarpRules.isPinned(self) || WildsShadows.isFlyingShadow(self)) {
            cir.setReturnValue(PoseType.FLY);
        } else if (WildsShadows.isShadow(self)) {
            boolean isMoving = Mth.square(self.getX() - self.xo) + Mth.square(self.getZ() - self.zo) > 1e-4;
            cir.setReturnValue(isMoving ? PoseType.WALK : PoseType.STAND);
        }
    }

    @Inject(method = "shouldRenderAtSqrDistance", at = @At("HEAD"), cancellable = true)
    private void hyperspace_wormholes$always(CallbackInfoReturnable<Boolean> cir) {
        if (StaticPokemon.isStatic((PokemonEntity) (Object) this)) cir.setReturnValue(true);
    }

    @Inject(method = "canBattle", at = @At("HEAD"), cancellable = true, remap = false)
    private void hyperspace_wormholes$notTheirs(Player player, CallbackInfoReturnable<Boolean> cir) {
        if (OwnEncounters.isHiddenFrom((PokemonEntity) (Object) this, player)) cir.setReturnValue(false);
    }

    @WrapMethod(method = "dropAllDeathLoot")
    private void hyperspace_wormholes$onlyTheirs(ServerLevel level, DamageSource source, Operation<Void> original) {
        OwnEncounters.runForViewerOf((PokemonEntity) (Object) this, () -> original.call(level, source));
    }
}
