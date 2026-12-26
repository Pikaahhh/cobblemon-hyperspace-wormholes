package dev.hyperspacewormholes.usum;

import com.cobblemon.mod.common.api.moves.animations.ActionEffectContext;
import com.cobblemon.mod.common.api.moves.animations.keyframes.ActionEffectKeyframe;
import kotlin.Unit;
import net.minecraft.world.entity.Entity;

import java.util.List;
import java.util.concurrent.CompletableFuture;

/** A move animation step that shakes the cameras of nearby players. */
public class CameraShakeKeyframe implements ActionEffectKeyframe {
    public static final String TYPE = "horizons_movefx:camera_shake";

    public float delay = 0;
    public float duration = 0.5f;
    public float from = 5;
    public float to = 5;
    public float rate = 10;

    @Override
    public CompletableFuture<Unit> play(ActionEffectContext context) {
        List<Entity> battlers = MoveFx.battlers(context);
        if (!battlers.isEmpty() && duration > 0) {
            MoveFx.sendNear(battlers, new CameraShakePayload(MoveFx.centre(battlers), Math.max(0, delay), duration,
                    Math.max(0, from), Math.max(0, to), Math.max(0, rate)));
        }
        return CompletableFuture.completedFuture(Unit.INSTANCE);
    }
}
