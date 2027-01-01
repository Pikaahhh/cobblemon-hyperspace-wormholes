package dev.hyperspacewormholes.wormholes.mixin;

import com.cobblemon.mod.common.api.scheduling.ScheduledTask;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.hyperspacewormholes.wormholes.ride.OwnEncounters;
import java.util.UUID;
import org.spongepowered.asm.mixin.*;

@Mixin(value = ScheduledTask.class, remap = false)
public abstract class OwnTaskMixin {
    @Unique private final UUID hyperspace_wormholes$owner = OwnEncounters.getCurrentOwner();

    // Moves and balls play their sounds a bit later, and by then we've lost track of who they're for
    @WrapMethod(method = "update")
    private void hyperspace_wormholes$onlyTheirs(float seconds, Operation<Void> original) {
        OwnEncounters.runForPlayer(hyperspace_wormholes$owner, () -> original.call(seconds));
    }
}
