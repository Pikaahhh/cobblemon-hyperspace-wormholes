package dev.hyperspacewormholes.usum;

import com.cobblemon.mod.common.api.moves.animations.ActionEffectContext;
import com.cobblemon.mod.common.api.moves.animations.keyframes.ActionEffectKeyframe;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import kotlin.Unit;

// Only runs its keyframes in builds without the sounds from the games
public class StandInKeyframe implements ActionEffectKeyframe {
    public List<ActionEffectKeyframe> keyframes = List.of();

    @Override
    public CompletableFuture<Unit> play(ActionEffectContext context) {
        CompletableFuture<Unit> done = new CompletableFuture<>();
        if (!UsumSounds.EVENTS.isEmpty() || keyframes == null || keyframes.isEmpty()) {
            done.complete(Unit.INSTANCE);
        } else {
            context.getActionEffect().chainKeyframes(context, keyframes.iterator(), done);
        }
        return done;
    }
}
