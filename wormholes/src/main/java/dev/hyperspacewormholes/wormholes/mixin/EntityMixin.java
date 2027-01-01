package dev.hyperspacewormholes.wormholes.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.hyperspacewormholes.wormholes.Wormholes;
import dev.hyperspacewormholes.wormholes.ride.*;
import dev.hyperspacewormholes.wormholes.world.Zone;
import it.unimi.dsi.fastutil.objects.Object2DoubleMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.fluids.FluidType;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(Entity.class)
public abstract class EntityMixin {
    private static final double SHALLOW = 0.5;
    @Shadow protected Object2DoubleMap<FluidType> forgeFluidTypeHeight;

    @Inject(method = "move", at = @At("HEAD"), cancellable = true)
    private void hyperspace_wormholes$pinInTunnel(CallbackInfo ci) {
        if (UltraWarpRules.isPinned((Entity) (Object) this)) ci.cancel();
    }

    @Inject(method = "collide", at = @At("RETURN"), cancellable = true)
    private void hyperspace_wormholes$zoneWall(CallbackInfoReturnable<Vec3> cir) {
        Entity self = (Entity) (Object) this;
        Zone zone = UltraZones.getZone(self.level());
        if (zone == null || !UltraZones.isStoppedByWalls(self)) return;
        Vec3 pos = self.position();
        Vec3 move = cir.getReturnValue();
        if (zone.walls() != null) {
            if (zone.walls().isEmpty() || zone.isCustom() && UltraZones.isCreative(self)) return;
            double halfWidth = Math.min(self.getBbWidth() / 2, zone.isCustom() ? 1 : 0.3);
            Vec3 allowed = zone.stopAtWalls(pos, move, halfWidth, self.getBbHeight());
            cir.setReturnValue(UltraZones.keepGrounded(self, pos, allowed));
            return;
        }

        // Anything that's already outside can still move, or it would be stuck there
        if (!UltraZones.allows(zone, self, pos.x, pos.y, pos.z)) return;
        if (UltraZones.allows(zone, self, pos.x + move.x, pos.y + move.y, pos.z + move.z)) return;
        cir.setReturnValue(hyperspace_wormholes$slideAlongEdge(zone, self, pos, move));
    }

    @Unique
    private static Vec3 hyperspace_wormholes$slideAlongEdge(Zone zone, Entity self, Vec3 pos, Vec3 move) {
        double moveY = move.y;
        if (moveY > 0) moveY = Math.min(moveY, Math.max(0, zone.ceiling() - pos.y));
        double y = pos.y + moveY;
        double moveX = UltraZones.allows(zone, self, pos.x + move.x, y, pos.z) ? move.x : 0;
        double moveZ = UltraZones.allows(zone, self, pos.x, y, pos.z + move.z) ? move.z : 0;
        if (!UltraZones.allows(zone, self, pos.x + moveX, y, pos.z + moveZ)) moveZ = 0;
        return new Vec3(moveX, moveY, moveZ);
    }

    @Inject(method = "updateSwimming", at = @At("TAIL"))
    private void hyperspace_wormholes$noSwimming(CallbackInfo ci) {
        Entity self = (Entity) (Object) this;
        if (self instanceof Player && self.isSwimming() && UltraWarpRules.isUnderwater(self)) self.setSwimming(false);
    }

    @Inject(method = "stopRiding", at = @At("HEAD"), cancellable = true)
    private void hyperspace_wormholes$stayOnMount(CallbackInfo ci) {
        if ((Object) this instanceof ServerPlayer player && UltraWarpRide.blocksDismount(player)) ci.cancel();
    }

    @Inject(method = "turn", at = @At("HEAD"), cancellable = true)
    private void hyperspace_wormholes$lockView(CallbackInfo ci) {
        if (UltraWarpRules.isViewLocked((Entity) (Object) this)) ci.cancel();
    }

    @Inject(method = "updateFluidHeightAndDoFluidPushing(Lnet/minecraft/tags/TagKey;D)Z", at = @At("RETURN"), cancellable = true)
    private void hyperspace_wormholes$wadeShallowWater(TagKey<Fluid> fluid, double motionScale,
                                                       CallbackInfoReturnable<Boolean> cir) {
        Entity self = (Entity) (Object) this;
        if (cir.getReturnValueZ() && fluid == FluidTags.WATER && self instanceof Player
                && self.level().dimension() == Wormholes.WILDS_WATER && self.getFluidHeight(FluidTags.WATER) < SHALLOW) {
            forgeFluidTypeHeight.removeDouble(NeoForgeMod.WATER_TYPE.value());
            cir.setReturnValue(false);
        }
    }

    @WrapMethod(method = "playSound(Lnet/minecraft/sounds/SoundEvent;FF)V")
    private void hyperspace_wormholes$heard(SoundEvent sound, float volume, float pitch, Operation<Void> original) {
        OwnEncounters.runForViewerOf((Entity) (Object) this, () -> original.call(sound, volume, pitch));
    }

    @Inject(method = "push(Lnet/minecraft/world/entity/Entity;)V", at = @At("HEAD"), cancellable = true)
    private void hyperspace_wormholes$noPush(Entity other, CallbackInfo ci) {
        if (OwnEncounters.cannotInteract((Entity) (Object) this, other)) ci.cancel();
    }

    @Inject(method = "canCollideWith", at = @At("HEAD"), cancellable = true)
    private void hyperspace_wormholes$noCollision(Entity other, CallbackInfoReturnable<Boolean> cir) {
        if (OwnEncounters.cannotInteract((Entity) (Object) this, other)) cir.setReturnValue(false);
    }
}
