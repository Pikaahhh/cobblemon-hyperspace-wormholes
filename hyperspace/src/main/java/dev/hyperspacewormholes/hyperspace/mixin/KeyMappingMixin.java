package dev.hyperspacewormholes.hyperspace.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import dev.hyperspacewormholes.hyperspace.MoveKeys;
import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Map;

/** Lets the move keys share a key with another mapping. */
@Mixin(KeyMapping.class)
public abstract class KeyMappingMixin {
    @Shadow @Final private static Map<String, KeyMapping> ALL;
    @Shadow @Final private static Map<InputConstants.Key, KeyMapping> MAP;

    @Inject(method = "resetMapping", at = @At("TAIL"))
    private static void hyperspace_wormholes$shareMoveKeys(CallbackInfo ci) {
        for (KeyMapping move : MoveKeys.keys) {
            InputConstants.Key key = ((KeyMappingKeyAccessor) move).hyperspace_wormholes$key();
            if (MAP.get(key) != move) continue;
            KeyMapping other = null;
            for (KeyMapping mapping : ALL.values()) {
                if (mapping != move && !MoveKeys.isMoveKey(mapping) && mapping.same(move)) other = mapping;
            }
            if (other != null) MAP.put(key, other);
        }
    }
}
