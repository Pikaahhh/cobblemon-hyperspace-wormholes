package dev.hyperspacewormholes.wormholes.mixin;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import dev.hyperspacewormholes.wormholes.ride.RuinGuzzlord;
import net.minecraft.world.entity.ai.control.BodyRotationControl;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Guzzlord would turn its head before its body
@Mixin(BodyRotationControl.class)
public abstract class GuzzlordTurnMixin {
    @Shadow @Final private Mob mob;

    @Inject(method = "clientTick", at = @At("HEAD"), cancellable = true)
    private void hyperspace_wormholes$turnWhole(CallbackInfo ci) {
        if (mob instanceof PokemonEntity pokemon && RuinGuzzlord.isTurning(pokemon)) {
            mob.yBodyRot = mob.getYRot();
            ci.cancel();
        }
    }
}
