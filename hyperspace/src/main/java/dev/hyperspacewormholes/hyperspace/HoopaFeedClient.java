package dev.hyperspacewormholes.hyperspace;

import com.cobblemon.mod.common.api.scheduling.SchedulingFunctionsKt;
import com.cobblemon.mod.common.client.entity.PokemonClientDelegate;
import com.cobblemon.mod.common.client.render.models.blockbench.PosableState;
import com.cobblemon.mod.common.client.render.models.blockbench.animation.PrimaryAnimation;
import com.cobblemon.mod.common.client.render.models.blockbench.bedrock.animation.*;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import java.util.*;
import kotlin.Unit;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;

public class HoopaFeedClient {
    private static final float FADE_IN = 0.25f, FADE_OUT = 0.4f;
    private static final double NEARLY_FADED = 0.15;
    private static final float MAX_TURN = 30f;
    private static final int MAX_WAIT = 40;
    private static final Map<Integer, PlayingAnimation> PLAYING = new HashMap<>();

    private static class PlayingAnimation {
        final String group;
        final String name;
        final boolean fadesIn, fadesOut;
        final long startTime;
        PrimaryAnimation animation;
        Float shownYaw;
        float yaw;

        PlayingAnimation(String animationName, long startTime, float yaw) {
            int slash = animationName.indexOf('/');
            boolean isConfined = slash < 0;
            group = isConfined ? HoopaFeed.GROUP : animationName.substring(0, slash);
            name = animationName.substring(slash + 1);
            fadesIn = isConfined || name.startsWith("summon");
            fadesOut = isConfined || name.startsWith("catch");
            this.startTime = startTime;
            this.yaw = yaw;
        }
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(HoopaFeed.HoopaAnimationPacket.TYPE, (packet, context) -> {
            Minecraft mc = context.client();
            if (mc.level != null) handlePacket(mc, packet);
        });
        ClientTickEvents.END_CLIENT_TICK.register(HoopaFeedClient::tick);
    }

    private static void handlePacket(Minecraft mc, HoopaFeed.HoopaAnimationPacket packet) {
        PlayingAnimation current = PLAYING.get(packet.entityId());
        PokemonClientDelegate state = null;
        if (mc.level.getEntity(packet.entityId()) instanceof PokemonEntity pokemon
                && pokemon.getDelegate() instanceof PokemonClientDelegate delegate) state = delegate;

        switch (packet.action()) {
            case PLAY -> {
                PLAYING.put(packet.entityId(), new PlayingAnimation(packet.animation(), mc.level.getGameTime(), packet.yaw()));
                tick(mc);
            }
            case STOP -> {
                PLAYING.remove(packet.entityId());
                boolean stillPlaying = current != null && state != null && state.getPrimaryAnimation() == current.animation;
                if (stillPlaying) state.setPrimaryAnimation(null);
            }
            case TURN -> {
                if (current != null) current.yaw = packet.yaw();
            }
            case SHRINK -> {
                if (state != null) shrink(state);
            }
        }
    }

    private static void shrink(PokemonClientDelegate state) {
        SchedulingFunctionsKt.lerpOnClient(0.4f, progress -> {
            state.setActiveSendoutScale(1 - progress);
            return Unit.INSTANCE;
        });
    }

    private static void tick(Minecraft mc) {
        if (mc.level == null) PLAYING.clear();
        PLAYING.entrySet().removeIf(entry -> !tickAnimation(mc.level, entry.getKey(), entry.getValue()));
    }

    private static boolean tickAnimation(ClientLevel level, int id, PlayingAnimation current) {
        long age = level.getGameTime() - current.startTime;
        float elapsed = age / 20f;
        BedrockAnimation animation = BedrockAnimationRepository.INSTANCE.getAnimationOrNull(current.group,
                "animation." + current.group + "." + current.name);
        if (animation == null) return false;
        double stopAt = animation.getAnimationLength();
        if (current.fadesOut) stopAt -= NEARLY_FADED;
        if (elapsed >= stopAt) return false;
        if (!(level.getEntity(id) instanceof PokemonEntity pokemon) || pokemon.isRemoved()
                || !(pokemon.getDelegate() instanceof PosableState state)) return age <= MAX_WAIT;

        turnTowardsYaw(pokemon, current);
        if (current.animation == null || state.getPrimaryAnimation() != current.animation) {
            startAnimation(state, current, animation, elapsed);
        }
        return true;
    }

    private static void startAnimation(PosableState state, PlayingAnimation current, BedrockAnimation animation, float elapsed) {
        float length = (float) animation.getAnimationLength();
        BedrockActiveAnimation activeAnimation = new BedrockActiveAnimation(animation);
        current.animation = new PrimaryAnimation(activeAnimation, progress -> {
            float fadeIn = current.fadesIn ? progress * length / FADE_IN : 1;
            float fadeOut = current.fadesOut ? (1 - progress) * length / FADE_OUT : 1;
            return Mth.clamp(Math.min(fadeIn, fadeOut), 0f, 1f);
        }, Set.of(), false);
        state.addPrimaryAnimation(current.animation);
        current.animation.setStarted(current.animation.getStarted() - elapsed);
        activeAnimation.setStartedSeconds(activeAnimation.getStartedSeconds() - elapsed);
    }

    private static void turnTowardsYaw(PokemonEntity pokemon, PlayingAnimation current) {
        float previousYaw = current.shownYaw == null ? pokemon.yBodyRot : current.shownYaw;
        float newYaw = Mth.approachDegrees(previousYaw, current.yaw, MAX_TURN);
        current.shownYaw = newYaw;
        HoopaBody.setYaw(pokemon, newYaw);
        pokemon.yRotO = previousYaw;
        pokemon.yBodyRotO = previousYaw;
        pokemon.yHeadRotO = previousYaw;
    }
}
