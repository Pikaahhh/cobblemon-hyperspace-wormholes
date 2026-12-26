package dev.hyperspacewormholes.hyperspace;

import com.cobblemon.mod.common.client.render.models.blockbench.PosableState;
import com.cobblemon.mod.common.client.render.models.blockbench.animation.PrimaryAnimation;
import com.cobblemon.mod.common.client.render.models.blockbench.bedrock.animation.BedrockActiveAnimation;
import com.cobblemon.mod.common.client.render.models.blockbench.bedrock.animation.BedrockAnimation;
import com.cobblemon.mod.common.client.render.models.blockbench.bedrock.animation.BedrockAnimationRepository;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;

/** Plays Hoopa's animations on the client when the server asks for them. */
public class HoopaFeedClient {
    private static final float FADE_IN = 0.25f, FADE_OUT = 0.4f, TURN = 30f;
    private static final int MAX_WAIT = 40;
    private static final Map<Integer, Run> runs = new HashMap<>();

    private static class Run {
        String motion;
        long start;
        PrimaryAnimation playing;
        float yaw;
        Float shown;
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(HoopaFeed.Play.TYPE, (payload, context) -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null) return;
            if (payload.motion().equals(HoopaFeed.Play.FACE)) {
                Run run = runs.get(payload.entity());
                if (run != null) run.yaw = payload.yaw();
                return;
            }
            Run old = runs.remove(payload.entity());
            if (payload.motion().isEmpty()) {
                if (old != null && mc.level.getEntity(payload.entity()) instanceof PokemonEntity pokemon
                        && pokemon.getDelegate() instanceof PosableState state && state.getPrimaryAnimation() == old.playing) {
                    state.setPrimaryAnimation(null);
                }
                return;
            }
            Run run = new Run();
            run.motion = payload.motion();
            run.start = mc.level.getGameTime();
            run.yaw = payload.yaw();
            runs.put(payload.entity(), run);
            tick(mc);
        });
        ClientTickEvents.END_CLIENT_TICK.register(HoopaFeedClient::tick);
    }

    private static void tick(Minecraft mc) {
        if (mc.level == null) {
            runs.clear();
            return;
        }
        long now = mc.level.getGameTime();
        Iterator<Map.Entry<Integer, Run>> it = runs.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Integer, Run> entry = it.next();
            Run run = entry.getValue();
            float elapsed = (now - run.start) / 20f;
            int slash = run.motion.indexOf('/');
            boolean chained = slash >= 0;
            String group = chained ? run.motion.substring(0, slash) : HoopaFeed.GROUP;
            String name = run.motion.substring(slash + 1);
            BedrockAnimation animation = BedrockAnimationRepository.INSTANCE.getAnimationOrNull(group, "animation." + group + "." + name);
            double endEarly = chained && !name.startsWith("catch") ? 0 : 0.15;
            if (animation == null || elapsed >= animation.getAnimationLength() - endEarly) {
                it.remove();
                continue;
            }
            if (!(mc.level.getEntity(entry.getKey()) instanceof PokemonEntity pokemon) || pokemon.isRemoved()
                    || !(pokemon.getDelegate() instanceof PosableState state)) {
                if (now - run.start > MAX_WAIT) it.remove();
                continue;
            }
            face(pokemon, run);
            if (run.playing != null && state.getPrimaryAnimation() == run.playing) continue;
            float length = (float) animation.getAnimationLength();
            float fadeIn = chained && !name.startsWith("summon") ? 0 : FADE_IN;
            float fadeOut = chained && !name.startsWith("catch") ? 0 : FADE_OUT;
            BedrockActiveAnimation active = new BedrockActiveAnimation(animation);
            PrimaryAnimation primary = new PrimaryAnimation(active, t -> weight(t, length, fadeIn, fadeOut), Set.of(), false);
            state.addPrimaryAnimation(primary);
            primary.setStarted(primary.getStarted() - elapsed);
            active.setStartedSeconds(active.getStartedSeconds() - elapsed);
            run.playing = primary;
        }
    }

    private static float weight(float progress, float length, float fadeIn, float fadeOut) {
        float in = fadeIn == 0 ? 1 : progress * length / fadeIn;
        float out = fadeOut == 0 ? 1 : (1 - progress) * length / fadeOut;
        return Mth.clamp(Math.min(in, out), 0f, 1f);
    }

    private static void face(PokemonEntity pokemon, Run run) {
        float before = run.shown == null ? pokemon.yBodyRot : run.shown;
        float now = Mth.approachDegrees(before, run.yaw, TURN);
        run.shown = now;
        pokemon.yRotO = before;
        pokemon.setYRot(now);
        pokemon.yBodyRotO = before;
        pokemon.setYBodyRot(now);
        pokemon.yHeadRotO = before;
        pokemon.setYHeadRot(now);
    }
}
