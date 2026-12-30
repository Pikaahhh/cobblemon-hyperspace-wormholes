package dev.hyperspacewormholes.hyperspace.mixin;

import com.cobblemon.mod.common.client.settings.ServerSettings;
import dev.hyperspacewormholes.hyperspace.LevelScaling;
import net.minecraft.client.multiplayer.ClientPacketListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Pokemon over Cobblemon's level cap would go missing from your party when you join
@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerMixin {
    @Inject(method = "<init>", at = @At("TAIL"))
    private void hyperspace_wormholes$raiseLevelCap(CallbackInfo ci) {
        LevelScaling.raiseLevelCap();
        ServerSettings.INSTANCE.setMaxPokemonLevel(Math.max(ServerSettings.INSTANCE.getMaxPokemonLevel(), LevelScaling.MAX_LEVEL));
    }
}
