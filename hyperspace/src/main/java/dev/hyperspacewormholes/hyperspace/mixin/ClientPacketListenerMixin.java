package dev.hyperspacewormholes.hyperspace.mixin;

import com.cobblemon.mod.common.Cobblemon;
import com.cobblemon.mod.common.client.settings.ServerSettings;
import dev.hyperspacewormholes.hyperspace.LevelScaling;
import net.minecraft.client.multiplayer.ClientPacketListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Cobblemon sends the party on join before its server settings, so a new client still has its own level cap of
 * 100 and boosted Pokemon fail to decode. NeoForge's join event comes too late for this.
 */
@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerMixin {
    @Inject(method = "<init>", at = @At("TAIL"))
    private void hyperspace_wormholes$raiseLevelCap(CallbackInfo ci) {
        if (ServerSettings.INSTANCE.getMaxPokemonLevel() < LevelScaling.maxLevel) ServerSettings.INSTANCE.setMaxPokemonLevel(LevelScaling.maxLevel);
        if (Cobblemon.INSTANCE.getConfig().getMaxPokemonLevel() < LevelScaling.maxLevel) Cobblemon.INSTANCE.getConfig().setMaxPokemonLevel(LevelScaling.maxLevel);
    }
}
