package dev.hyperspacewormholes.usum;

import com.cobblemon.mod.common.api.moves.animations.*;
import com.cobblemon.mod.common.api.moves.animations.keyframes.ActionEffectKeyframe;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import kotlin.Unit;
import net.minecraft.world.entity.Entity;

public class CameraShakeKeyframe implements ActionEffectKeyframe {
    public float delay = 0;
    public float duration = 0.5f;
    public float from = 5, to = 5;
    public float rate = 10;

    @Override
    public CompletableFuture<Unit> play(ActionEffectContext context) {
        List<Entity> battlers = MoveFx.getEntities(context, EntityProvider.class);
        if (!battlers.isEmpty() && duration > 0) {
            CameraShakePayload shake = new CameraShakePayload(MoveFx.getCentre(battlers), Math.max(0, delay), duration,
                    Math.max(0, from), Math.max(0, to), Math.max(0, rate));
            MoveFx.sendNearby(battlers, shake);
        }
        return CompletableFuture.completedFuture(Unit.INSTANCE);
    }
}
