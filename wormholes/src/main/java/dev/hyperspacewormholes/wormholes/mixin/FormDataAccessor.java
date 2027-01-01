package dev.hyperspacewormholes.wormholes.mixin;

import com.cobblemon.mod.common.api.riding.RidingProperties;
import com.cobblemon.mod.common.pokemon.FormData;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value = FormData.class, remap = false)
public interface FormDataAccessor {
    @Accessor("_riding")
    void hyperspace_wormholes$setRiding(RidingProperties riding);
}
