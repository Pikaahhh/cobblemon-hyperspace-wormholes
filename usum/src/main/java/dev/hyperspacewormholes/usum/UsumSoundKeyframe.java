package dev.hyperspacewormholes.usum;

import com.cobblemon.mod.common.api.molang.ExpressionLike;
import com.cobblemon.mod.common.api.moves.animations.ActionEffectContext;
import com.cobblemon.mod.common.api.moves.animations.EntityProvider;
import com.cobblemon.mod.common.api.moves.animations.UsersProvider;
import com.cobblemon.mod.common.api.moves.animations.keyframes.ActionEffectKeyframe;
import com.cobblemon.mod.common.api.moves.animations.keyframes.EntityConditionalActionEffectKeyframe;
import com.cobblemon.mod.common.api.scheduling.SchedulingFunctionsKt;
import com.cobblemon.mod.common.util.MoLangExtensionsKt;
import kotlin.Unit;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/** A move animation step that plays one of the extra move sounds. */
public class UsumSoundKeyframe implements ActionEffectKeyframe, EntityConditionalActionEffectKeyframe {
    public static final String TYPE = "horizons_movefx:usum_sound";
    private static final float HEARING = 48;

    public String sound = "";
    public float delay = 0;
    public float volume = 1;
    public float pitch = 1;
    public String entityCondition = "q.entity.is_user";

    private transient ExpressionLike condition;

    @Override
    public ExpressionLike getEntityCondition() {
        if (condition == null) condition = MoLangExtensionsKt.asExpressionLike(entityCondition);
        return condition;
    }

    @Override
    public CompletableFuture<Unit> play(ActionEffectContext context) {
        if (!UsumSounds.events().contains(sound)) return CompletableFuture.completedFuture(Unit.INSTANCE);
        List<Entity> sources = new ArrayList<>();
        for (Object provider : context.getProviders()) {
            if (!(provider instanceof EntityProvider entities)) continue;
            boolean user = provider instanceof UsersProvider;
            for (Entity entity : entities.getEntities()) {
                if (!sources.contains(entity) && test(context, entity, user)) sources.add(entity);
            }
        }
        if (sources.isEmpty()) return CompletableFuture.completedFuture(Unit.INSTANCE);
        SoundEvent event = SoundEvent.createFixedRangeEvent(ResourceLocation.fromNamespaceAndPath(UsumSounds.NAMESPACE, sound),
                HEARING);
        float clampedVolume = Mth.clamp(volume, 0, 4);
        float clampedPitch = Mth.clamp(pitch, 0.5f, 2f);
        Runnable playSounds = () -> {
            for (Entity entity : sources) {
                if (entity.isRemoved() || !(entity.level() instanceof ServerLevel level)) continue;
                if (level.players().stream().anyMatch(p -> p != entity && !entity.broadcastToPlayer(p))) {
                    level.playSound(null, entity, event, entity.getSoundSource(), clampedVolume, clampedPitch);
                    continue;
                }
                level.playSound(null, entity.getX(), entity.getY() + entity.getBbHeight() / 2, entity.getZ(), event,
                        entity.getSoundSource(), clampedVolume, clampedPitch);
            }
        };
        if (delay > 0) {
            SchedulingFunctionsKt.delayedFuture(delay).thenRun(playSounds);
        } else {
            playSounds.run();
        }
        return CompletableFuture.completedFuture(Unit.INSTANCE);
    }
}
