package dev.hyperspacewormholes.wormholes.boss.mixin;

import com.cobblemon.mod.common.battles.ActiveBattlePokemon;
import com.cobblemon.mod.common.battles.Targetable;
import dev.hyperspacewormholes.wormholes.boss.BossActor;
import dev.hyperspacewormholes.wormholes.boss.Bosses;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Sends a trainer's Pokemon out on their own spot in a boss fight. In a lopsided one Cobblemon's lookup for the
 * Pokemon opposite throws inside the send-out's future, which leaves the battle waiting forever.
 */
@Mixin(value = ActiveBattlePokemon.class, remap = false)
public abstract class BossSendOutMixin {
    @Inject(method = "getSendOutPosition", at = @At("HEAD"), cancellable = true)
    private void hyperspace_wormholes$reservedSpot(CallbackInfoReturnable<Vec3> cir) {
        Vec3 at = Bosses.sendOutAt((ActiveBattlePokemon) (Object) this);
        if (at != null) cir.setReturnValue(at);
    }

    @Inject(method = "getOppositeOpponent", at = @At("HEAD"), cancellable = true)
    private void hyperspace_wormholes$opposite(CallbackInfoReturnable<Targetable> cir) {
        Targetable opposite = BossActor.opposite((ActiveBattlePokemon) (Object) this);
        if (opposite != null) cir.setReturnValue(opposite);
    }
}
