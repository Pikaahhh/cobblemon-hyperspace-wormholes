package dev.hyperspacewormholes.hyperspace;

import com.bedrockk.molang.runtime.MoLangRuntime;
import com.bedrockk.molang.runtime.struct.QueryStruct;
import com.bedrockk.molang.runtime.value.DoubleValue;
import com.cobblemon.mod.common.api.molang.*;
import com.cobblemon.mod.common.api.moves.animations.*;
import com.cobblemon.mod.common.api.moves.animations.keyframes.*;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.cobblemon.mod.common.net.messages.client.effect.SpawnSnowstormParticlePacket;
import java.util.*;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

public class MoveTimeline {
    private static final List<Burst> bursts = new ArrayList<>();

    private record Burst(ServerLevel level, int playAt, String effect, Vec3 pos) {}

    private record TimedKeyframe(ActionEffectKeyframe keyframe, double seconds) {
        boolean isOnTarget() {
            return keyframe instanceof EntityConditionalActionEffectKeyframe conditional
                    && String.valueOf(conditional.getEntityCondition()).replace(" ", "").contains("is_user==false");
        }
    }

    private final ActionEffectTimeline timeline;

    private MoveTimeline(ActionEffectTimeline timeline) {
        this.timeline = timeline;
    }

    static MoveTimeline of(String move) {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath("cobblemon", move.toLowerCase(Locale.ROOT));
        return new MoveTimeline(ActionEffects.INSTANCE.getActionEffects().getOrDefault(id, ActionEffectTimeline.Companion.getNONE()));
    }

    public static List<String> getAnimations(String move, boolean physical) {
        String name = move.toLowerCase(Locale.ROOT);
        String category = physical ? "physical" : "special";
        List<String> names = new ArrayList<>();
        of(name).timeline.getTimeline().stream().filter(AnimationActionEffectKeyframe.class::isInstance).findFirst()
                .ifPresent(keyframe -> names.addAll(((AnimationActionEffectKeyframe) keyframe).getAnimation()));
        // Some of the names are MoLang and only these two can be worked out from here
        Collections.replaceAll(names, "q.move.name", name);
        Collections.replaceAll(names, "q.move.damage_category", category);
        names.removeIf(entry -> entry.startsWith("q."));
        if (!names.contains(name)) names.addFirst(name);
        names.add(category);
        return names.stream().distinct().toList();
    }

    boolean run(PokemonEntity user, Entity target) {
        if (timeline == ActionEffectTimeline.Companion.getNONE()) return false;
        try {
            List<Object> providers = new ArrayList<>(List.of(new UsersProvider(user), new TargetsProvider(target)));
            timeline.run(new ActionEffectContext(timeline, new HashSet<>(), providers, createRuntime(), false, false,
                    new ArrayList<>(), user.level()));
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    // When the hit lands. That's when the timeline lets the battle go on, or the first thing it does to the target
    int getContactTicks() {
        List<TimedKeyframe> times = getKeyframeTimes();
        return times.stream().filter(timed -> timed.keyframe instanceof RemoveHoldsActionEffectKeyframe).findFirst()
                .or(() -> times.stream().filter(TimedKeyframe::isOnTarget).findFirst())
                .map(timed -> (int) Math.round(timed.seconds * 20) + 10).orElse(-1);
    }

    // For targets that aren't a Pokemon. The timeline would only play these on one
    void queueParticles(ServerLevel level, Vec3 pos) {
        for (TimedKeyframe timed : getKeyframeTimes()) {
            if (!timed.isOnTarget()) continue;
            if (!(timed.keyframe instanceof EntityParticlesActionEffectKeyframe particles) || particles.getEffect() == null) continue;
            int playAt = level.getServer().getTickCount() + (int) Math.round(timed.seconds * 20);
            bursts.add(new Burst(level, playAt, particles.getEffect(), pos));
        }
    }

    static void playParticles(MinecraftServer server) {
        bursts.removeIf(burst -> {
            if (burst.playAt > server.getTickCount()) return false;
            new SpawnSnowstormParticlePacket(ResourceLocation.parse(burst.effect), burst.pos)
                    .sendToPlayers(PlayerLookup.around(burst.level, burst.pos, 64));
            return true;
        });
    }

    private List<TimedKeyframe> getKeyframeTimes() {
        MoLangRuntime runtime = createRuntime();
        List<TimedKeyframe> times = new ArrayList<>();
        double seconds = 0;
        for (ActionEffectKeyframe keyframe : timeline.getTimeline()) {
            if (keyframe instanceof PauseActionEffectKeyframe pause) seconds += pause.getPause().resolveDouble(runtime);
            else seconds += getDelaySeconds(keyframe, runtime);
            times.add(new TimedKeyframe(keyframe, seconds));
        }
        return times;
    }

    private static double getDelaySeconds(ActionEffectKeyframe keyframe, MoLangRuntime runtime) {
        try {
            Object delay = keyframe.getClass().getMethod("getDelay").invoke(keyframe);
            if (delay instanceof ExpressionLike expression) return Math.max(0, expression.resolveDouble(runtime));
            return 0;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return 0;
        }
    }

    private static MoLangRuntime createRuntime() {
        MoLangRuntime runtime = new MoLangRuntime();
        QueryStruct query = runtime.getEnvironment().query;
        MoLangFunctions.INSTANCE.addStandardFunctions(query);
        // Timelines ask for these and a quick battle never misses
        query.addFunction("missed", params -> DoubleValue.ZERO);
        query.addFunction("failed", params -> DoubleValue.ZERO);
        return runtime;
    }
}
