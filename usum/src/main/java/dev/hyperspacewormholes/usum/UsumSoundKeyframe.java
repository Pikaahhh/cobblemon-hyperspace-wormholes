package dev.hyperspacewormholes.usum;

import com.cobblemon.mod.common.api.molang.ExpressionLike;
import com.cobblemon.mod.common.api.moves.animations.*;
import com.cobblemon.mod.common.api.moves.animations.keyframes.*;
import com.cobblemon.mod.common.api.scheduling.SchedulingFunctionsKt;
import com.cobblemon.mod.common.util.MoLangExtensionsKt;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import kotlin.Unit;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;

public class UsumSoundKeyframe implements ActionEffectKeyframe, EntityConditionalActionEffectKeyframe {
    private static final float HEARING = 48;

    public String sound = "";
    public float delay = 0;
    public float volume = 1;
    public float pitch = 1;
    public String entityCondition = "q.entity.is_user";

    @Override
    public ExpressionLike getEntityCondition() {
        return MoLangExtensionsKt.asExpressionLike(entityCondition);
    }

    @Override
    public CompletableFuture<Unit> play(ActionEffectContext context) {
        if (!UsumSounds.EVENTS.contains(sound)) return CompletableFuture.completedFuture(Unit.INSTANCE);
        Set<Entity> sources = new LinkedHashSet<>();
        for (Object provider : context.getProviders()) {
            if (!(provider instanceof EntityProvider entities)) continue;
            for (Entity entity : entities.getEntities()) {
                if (test(context, entity, provider instanceof UsersProvider)) sources.add(entity);
            }
        }
        if (delay > 0) SchedulingFunctionsKt.delayedFuture(delay).thenRun(() -> sources.forEach(this::playFrom));
        else sources.forEach(this::playFrom);
        return CompletableFuture.completedFuture(Unit.INSTANCE);
    }

    private void playFrom(Entity entity) {
        if (entity.isRemoved() || !(entity.level() instanceof ServerLevel level)) return;
        SoundEvent soundEvent =
                SoundEvent.createFixedRangeEvent(ResourceLocation.fromNamespaceAndPath(UsumSounds.NAMESPACE, sound), HEARING);
        float loudness = Mth.clamp(volume, 0, 4);
        float tone = Mth.clamp(pitch, 0.5f, 2f);
        // Anyone who can't see the entity won't hear a sound that's played on it
        if (level.players().stream().anyMatch(player -> player != entity && !entity.broadcastToPlayer(player))) {
            level.playSound(null, entity, soundEvent, entity.getSoundSource(), loudness, tone);
        } else {
            level.playSound(null, entity.getX(), entity.getY() + entity.getBbHeight() / 2, entity.getZ(), soundEvent,
                    entity.getSoundSource(), loudness, tone);
        }
    }
}
