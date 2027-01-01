package dev.hyperspacewormholes.wormholes.boss.mixin;

import com.cobblemon.mod.common.api.battles.model.actor.BattleActor;
import dev.hyperspacewormholes.wormholes.boss.Bosses;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = BattleActor.class, remap = false)
public abstract class BossMenuMixin {
    @Inject(method = "turn", at = @At("HEAD"), cancellable = true)
    private void hyperspace_wormholes$waitForEveryone(CallbackInfo ci) {
        if (Bosses.holdTurn((BattleActor) (Object) this)) ci.cancel();
    }
}
