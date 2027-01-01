package dev.hyperspacewormholes.wormholes.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.hyperspacewormholes.wormholes.ride.*;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(Player.class)
public abstract class PlayerMixin {
    @Inject(method = "isAffectedByFluids", at = @At("HEAD"), cancellable = true)
    private void hyperspace_wormholes$walkTheSeaFloor(CallbackInfoReturnable<Boolean> cir) {
        if (UltraWarpRules.isUnderwater((Player) (Object) this)) cir.setReturnValue(false);
    }

    @Inject(method = "wantsToStopRiding", at = @At("HEAD"), cancellable = true)
    private void hyperspace_wormholes$stayMounted(CallbackInfoReturnable<Boolean> cir) {
        if (UltraWarpRules.isPinned((Player) (Object) this)) cir.setReturnValue(false);
    }

    @WrapMethod(method = "attack")
    private void hyperspace_wormholes$onlyTheirs(Entity target, Operation<Void> original) {
        OwnEncounters.runForViewerOf(target, () -> original.call(target));
    }

    @WrapMethod(method = "playSound")
    private void hyperspace_wormholes$heard(SoundEvent sound, float volume, float pitch, Operation<Void> original) {
        OwnEncounters.runForViewerOf((Player) (Object) this, () -> original.call(sound, volume, pitch));
    }
}
