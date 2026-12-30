package dev.hyperspacewormholes.hyperspace.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import dev.hyperspacewormholes.hyperspace.MoveKeys;
import java.util.Map;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// A key only works for one thing at a time in Minecraft. If something else is on a move's key, let that have it
@Mixin(KeyMapping.class)
public abstract class KeyMappingMixin {
    @Shadow @Final private static Map<String, KeyMapping> ALL;
    @Shadow @Final private static Map<InputConstants.Key, KeyMapping> MAP;

    @Inject(method = "resetMapping", at = @At("TAIL"))
    private static void hyperspace_wormholes$shareMoveKeys(CallbackInfo ci) {
        for (KeyMapping move : MoveKeys.keys) {
            InputConstants.Key key = KeyBindingHelper.getBoundKeyOf(move);
            if (MAP.get(key) != move) continue;
            for (KeyMapping other : ALL.values()) {
                if (!MoveKeys.keys.contains(other) && other.same(move)) MAP.put(key, other);
            }
        }
    }
}
