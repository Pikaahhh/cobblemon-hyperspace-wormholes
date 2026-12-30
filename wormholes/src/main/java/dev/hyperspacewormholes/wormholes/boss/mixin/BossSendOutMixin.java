package dev.hyperspacewormholes.wormholes.boss.mixin;

import com.cobblemon.mod.common.battles.*;
import dev.hyperspacewormholes.wormholes.boss.*;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = ActiveBattlePokemon.class, remap = false)
public abstract class BossSendOutMixin {
    @Inject(method = "getSendOutPosition", at = @At("HEAD"), cancellable = true)
    private void hyperspace_wormholes$reservedSpot(CallbackInfoReturnable<Vec3> cir) {
        Vec3 at = Bosses.getSendOutPos((ActiveBattlePokemon) (Object) this);
        if (at != null) cir.setReturnValue(at);
    }

    @Inject(method = "getOppositeOpponent", at = @At("HEAD"), cancellable = true)
    private void hyperspace_wormholes$opposite(CallbackInfoReturnable<Targetable> cir) {
        Targetable opposite = BossActor.findOpposite((ActiveBattlePokemon) (Object) this);
        if (opposite != null) cir.setReturnValue(opposite);
    }
}
