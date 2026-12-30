package dev.hyperspacewormholes.wormholes.mixin;

import dev.hyperspacewormholes.wormholes.client.LateSpawns;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(ClientLevel.class)
public abstract class LateSpawnLevelMixin {
    @Inject(method = "addEntity", at = @At("TAIL"))
    private void hyperspace_wormholes$late(Entity entity, CallbackInfo ci) {
        LateSpawns.onAdded((ClientLevel) (Object) this, entity);
    }
}
