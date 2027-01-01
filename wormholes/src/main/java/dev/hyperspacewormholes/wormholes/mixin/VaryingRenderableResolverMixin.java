package dev.hyperspacewormholes.wormholes.mixin;

import com.cobblemon.mod.common.client.render.models.blockbench.PosableModel;
import com.cobblemon.mod.common.client.render.VaryingRenderableResolver;
import com.llamalad7.mixinextras.injector.wrapoperation.*;
import dev.hyperspacewormholes.wormholes.client.PassengerSeats;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value = VaryingRenderableResolver.class, remap = false)
public abstract class VaryingRenderableResolverMixin {
    @WrapOperation(method = "getPoser", require = 0, at = @At(value = "INVOKE",
            target = "Lcom/cobblemon/mod/common/client/render/models/blockbench/PosableModel;initializeLocatorAccess()V"))
    private void hyperspace_wormholes$passengerSeats(PosableModel model, Operation<Void> original) {
        original.call(model);
        PassengerSeats.addSeats(((VaryingRenderableResolver) (Object) this).getName().toString(), model);
    }
}
