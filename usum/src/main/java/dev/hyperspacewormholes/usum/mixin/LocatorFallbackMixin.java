package dev.hyperspacewormholes.usum.mixin;

import com.cobblemon.mod.common.client.net.effect.SpawnSnowstormEntityParticleHandler;
import com.cobblemon.mod.common.net.messages.client.effect.SpawnSnowstormEntityParticlePacket;
import dev.hyperspacewormholes.usum.client.BodyLocators;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = SpawnSnowstormEntityParticleHandler.class, remap = false)
public abstract class LocatorFallbackMixin {
    @Inject(method = "handle", at = @At("HEAD"), require = 0)
    private void horizons_movefx$bodyLocators(SpawnSnowstormEntityParticlePacket packet, Minecraft client, CallbackInfo ci) {
        ClientLevel level = client.level;
        if (level == null) return;
        BodyLocators.addMissingLocators(level.getEntity(packet.getSourceEntityId()));
        Integer target = packet.getTargetedEntityId();
        if (target != null) BodyLocators.addMissingLocators(level.getEntity(target));
    }
}
