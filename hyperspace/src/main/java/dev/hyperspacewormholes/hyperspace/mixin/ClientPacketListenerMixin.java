package dev.hyperspacewormholes.hyperspace.mixin;

import com.cobblemon.mod.common.Cobblemon;
import com.cobblemon.mod.common.client.settings.ServerSettings;
import dev.hyperspacewormholes.hyperspace.LevelScaling;
import net.minecraft.client.multiplayer.ClientPacketListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Keeps Pokemon over Cobblemon's level cap in your party when you join. */
@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerMixin {
    @Inject(method = "<init>", at = @At("TAIL"))
    private void hyperspace_wormholes$raiseLevelCap(CallbackInfo ci) {
        if (ServerSettings.INSTANCE.getMaxPokemonLevel() < LevelScaling.maxLevel) ServerSettings.INSTANCE.setMaxPokemonLevel(LevelScaling.maxLevel);
        if (Cobblemon.INSTANCE.getConfig().getMaxPokemonLevel() < LevelScaling.maxLevel) Cobblemon.INSTANCE.getConfig().setMaxPokemonLevel(LevelScaling.maxLevel);
    }
}
