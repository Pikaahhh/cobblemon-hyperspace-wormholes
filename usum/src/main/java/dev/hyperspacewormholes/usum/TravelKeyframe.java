package dev.hyperspacewormholes.usum;

import com.cobblemon.mod.common.api.moves.animations.*;
import com.cobblemon.mod.common.api.moves.animations.keyframes.ActionEffectKeyframe;
import com.cobblemon.mod.common.api.scheduling.SchedulingFunctionsKt;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import kotlin.Unit;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

public class TravelKeyframe implements ActionEffectKeyframe {
    public float speed = 12;
    public float min = 0.1f, max = 2.5f;
    public float add = 0;
    public float fallback = 0.4f;

    @Override
    public CompletableFuture<Unit> play(ActionEffectContext context) {
        List<Entity> users = MoveFx.getEntities(context, UsersProvider.class);
        List<Entity> targets = MoveFx.getEntities(context, TargetsProvider.class);
        float seconds = fallback;
        if (!users.isEmpty() && !targets.isEmpty() && speed > 0) {
            Entity user = users.getFirst();
            Entity target = targets.getFirst();
            double distance = getMiddle(user).distanceTo(getMiddle(target));
            if (user != target && user.level() == target.level()) seconds = Mth.clamp((float) (distance / speed), min, max);
        }
        return SchedulingFunctionsKt.delayedFuture(Math.max(0, seconds + add));
    }

    private static Vec3 getMiddle(Entity entity) {
        return entity.position().add(0, entity.getBbHeight() / 2, 0);
    }
}
