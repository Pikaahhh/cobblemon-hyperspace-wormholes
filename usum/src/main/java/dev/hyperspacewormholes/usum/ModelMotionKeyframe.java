package dev.hyperspacewormholes.usum;

import com.cobblemon.mod.common.api.moves.animations.ActionEffectContext;
import com.cobblemon.mod.common.api.moves.animations.EntityProvider;
import com.cobblemon.mod.common.api.moves.animations.TargetsProvider;
import com.cobblemon.mod.common.api.moves.animations.UsersProvider;
import com.cobblemon.mod.common.api.moves.animations.keyframes.ActionEffectKeyframe;
import kotlin.Unit;
import net.minecraft.world.entity.Entity;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/** A move animation step that moves the user's or target's model. */
public class ModelMotionKeyframe implements ActionEffectKeyframe {
    public static final String TYPE = "horizons_movefx:model_motion";

    public String who = "user";
    public float delay = 0;
    public float[][] keys = new float[0][];

    @Override
    public CompletableFuture<Unit> play(ActionEffectContext context) {
        List<Entity> users = new ArrayList<>(), targets = new ArrayList<>();
        for (Object provider : context.getProviders()) {
            if (provider instanceof TargetsProvider) targets.addAll(((EntityProvider) provider).getEntities());
            else if (provider instanceof UsersProvider) users.addAll(((EntityProvider) provider).getEntities());
        }
        boolean moveTargets = "target".equals(who);
        List<Entity> movers = moveTargets ? targets : users;
        if (movers.isEmpty() || keys.length == 0) return CompletableFuture.completedFuture(Unit.INSTANCE);
        List<Entity> battlers = MoveFx.battlers(context);
        for (Entity mover : movers) {
            List<Entity> others = moveTargets ? users : targets;
            Entity other = others.isEmpty() ? null : others.getFirst();
            double distance = other == null || other == mover || other.level() != mover.level() ? 0
                    : Math.hypot(other.getX() - mover.getX(), other.getZ() - mover.getZ());
            List<Float> flat = new ArrayList<>();
            for (float[] key : keys) {
                if (key == null || key.length == 0) continue;
                float reach = key.length > ModelMotionPayload.STRIDE ? key[ModelMotionPayload.STRIDE] : 0f;
                for (int i = 0; i < ModelMotionPayload.STRIDE; i++) {
                    float value = i < key.length ? key[i] : i >= 7 ? 1f : 0f;
                    if (i == 1) value += (float) (reach * distance);
                    flat.add(value);
                }
            }
            if (!flat.isEmpty()) {
                MoveFx.sendNear(battlers, new ModelMotionPayload(mover.getId(), Math.max(0, delay), flat));
            }
        }
        return CompletableFuture.completedFuture(Unit.INSTANCE);
    }
}
