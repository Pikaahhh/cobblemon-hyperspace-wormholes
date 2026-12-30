package dev.hyperspacewormholes.usum;

import com.cobblemon.mod.common.api.moves.animations.*;
import com.cobblemon.mod.common.api.moves.animations.keyframes.ActionEffectKeyframe;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import kotlin.Unit;
import net.minecraft.world.entity.Entity;

public class ModelMotionKeyframe implements ActionEffectKeyframe {
    private static final int KEY_SIZE = ModelMotionPayload.KEY_SIZE;
    private static final int FORWARD = 1;
    private static final int FIRST_SIZE = 7;

    public String who = "user";
    public float delay = 0;
    public float[][] keys = new float[0][];

    @Override
    public CompletableFuture<Unit> play(ActionEffectContext context) {
        List<Entity> movers = MoveFx.getEntities(context, UsersProvider.class);
        List<Entity> others = MoveFx.getEntities(context, TargetsProvider.class);
        if ("target".equals(who)) {
            List<Entity> users = movers;
            movers = others;
            others = users;
        }
        for (Entity mover : movers) {
            double distance = 0;
            if (!others.isEmpty() && others.getFirst().level() == mover.level()) {
                Entity other = others.getFirst();
                distance = Math.hypot(other.getX() - mover.getX(), other.getZ() - mover.getZ());
            }
            List<Float> values = new ArrayList<>();
            for (float[] key : keys) {
                if (key != null && key.length > 0) addKey(values, key, distance);
            }
            if (values.isEmpty()) continue;
            ModelMotionPayload motion = new ModelMotionPayload(mover.getId(), Math.max(0, delay), values);
            MoveFx.sendNearby(MoveFx.getEntities(context, EntityProvider.class), motion);
        }
        return CompletableFuture.completedFuture(Unit.INSTANCE);
    }

    private static void addKey(List<Float> values, float[] key, double distance) {
        for (int i = 0; i < KEY_SIZE; i++) {
            float value = i >= FIRST_SIZE ? 1 : 0;
            if (i < key.length) value = key[i];
            // An extra number is how much of the way to the other Pokemon it goes
            if (i == FORWARD && key.length > KEY_SIZE) value += (float) (key[KEY_SIZE] * distance);
            values.add(value);
        }
    }
}
