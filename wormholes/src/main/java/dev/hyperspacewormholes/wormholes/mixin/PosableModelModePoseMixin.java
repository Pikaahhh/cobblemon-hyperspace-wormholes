package dev.hyperspacewormholes.wormholes.mixin;

import com.cobblemon.mod.common.client.render.models.blockbench.PosableModel;
import com.cobblemon.mod.common.client.render.models.blockbench.PosableState;
import dev.hyperspacewormholes.wormholes.client.render.ModePoses;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Holds the Pokemon drawn on the mode screen in their own poses (ModePoses). */
@Mixin(value = PosableModel.class, remap = false)
public abstract class PosableModelModePoseMixin {
    @Inject(method = "applyAnimations", at = @At("TAIL"))
    private void hyperspace_wormholes$holdModePose(Entity entity, PosableState state, float limbSwing, float limbSwingAmount,
                                                   float ageInTicks, float headYaw, float headPitch, CallbackInfo ci) {
        if (entity == null) ModePoses.apply((PosableModel) (Object) this, state);
    }
}
