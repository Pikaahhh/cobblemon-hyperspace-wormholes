package dev.hyperspacewormholes.wormholes.mixin;

import dev.hyperspacewormholes.wormholes.ride.*;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "net.minecraft.server.level.ChunkMap$TrackedEntity")
public abstract class TrackedEntityMixin implements OwnEncounters.Tracked {
    @Shadow @Final Entity entity;
    @Shadow public abstract void updatePlayers(List<ServerPlayer> players);

    @Inject(method = "getEffectiveRange", at = @At("RETURN"), cancellable = true)
    private void hyperspace_wormholes$statueRange(CallbackInfoReturnable<Integer> cir) {
        int range = StaticPokemon.getTrackingRange(entity);
        if (range > cir.getReturnValue()) cir.setReturnValue(range);
    }

    @Override
    public void hyperspace_wormholes$retrack(List<ServerPlayer> players) {
        updatePlayers(players);
    }
}
