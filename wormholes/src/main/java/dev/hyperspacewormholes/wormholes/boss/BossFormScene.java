package dev.hyperspacewormholes.wormholes.boss;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.cobblemon.mod.common.pokemon.Pokemon;
import dev.hyperspacewormholes.wormholes.Wormholes;
import java.util.*;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;

public final class BossFormScene {
    private static final int DEFAULT_SCALE_TICKS = 40;

    private final Boss boss;
    private float scaleFrom;
    private float scaleTo;
    private int scaleTick;
    private int scaleTicks;
    private int effectTick;
    private int ticksUntilResume;
    private @Nullable BossDef.FormEffect effect;

    BossFormScene(Boss boss) {
        this.boss = boss;
    }

    void start(BossDef.Form form) {
        if (form.scale() > 0) {
            scaleFrom = boss.entity.getPokemon().getScaleModifier();
            scaleTo = form.scale();
            scaleTick = 0;
            scaleTicks = form.powerUpTicks() > 0 ? form.powerUpTicks() : DEFAULT_SCALE_TICKS;
        }
        if (form.effect() != null) {
            effect = form.effect();
            effectTick = 0;
        }
    }

    void resumeIn(int ticks) {
        ticksUntilResume = ticks;
    }

    void tick() {
        if (scaleTicks > 0) tickScale();
        if (effect != null && effectTick >= effect.at()) tickEffect();
        effectTick++;
        if (ticksUntilResume > 0) {
            ticksUntilResume--;
            if (ticksUntilResume == 0) boss.resume();
        }
    }

    private void tickEffect() {
        boolean played = effectTick == effect.at() && playMegaShowdownEffect();
        boolean isLastTick = effectTick >= effect.at() + effect.ticks() - 1;
        if (played || !spawnParticles() || isLastTick) effect = null;
    }

    private void tickScale() {
        scaleTick++;
        float progress = Math.min(1f, scaleTick / (float) scaleTicks);
        float eased = progress * progress * (3f - 2f * progress);
        boss.entity.getPokemon().setScaleModifier(Mth.lerp(eased, scaleFrom, scaleTo));
        boss.entity.refreshDimensions();
        if (progress >= 1f) scaleTicks = 0;
    }

    private boolean playMegaShowdownEffect() {
        try {
            playEffect(boss.entity.getPokemon(), effect.id(), effect.aspects(), true);
            return true;
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            return false;
        }
    }

    public static void playEffect(Pokemon pokemon, String id, List<String> aspects, boolean needsEffect)
            throws ReflectiveOperationException {
        Class<?> type = Class.forName("com.github.yajatkaul.mega_showdown.api.codec.Effect");
        Object effect = type.getMethod("getEffect", String.class).invoke(null, id);
        // It gives you an empty one for ids it doesn't know
        if (needsEffect && effect.equals(type.getMethod("empty").invoke(null))) throw new NoSuchElementException(id);
        type.getMethod("applyEffects", Pokemon.class, List.class, Optional.class, PokemonEntity.class)
                .invoke(effect, pokemon, aspects, Optional.empty(), null);
    }

    private boolean spawnParticles() {
        if (!(BuiltInRegistries.PARTICLE_TYPE.get(ResourceLocation.tryParse(effect.id())) instanceof SimpleParticleType type)) {
            Wormholes.LOGGER.warn("[boss] {}'s form effect {} is neither a Mega Showdown effect nor a simple particle", boss.getNameText(),
                    effect.id());
            return false;
        }
        PokemonEntity entity = boss.entity;
        float width = entity.getBbWidth() / 2;
        float height = entity.getBbHeight() / 2;
        boss.level.sendParticles(type, entity.getX(), entity.getY() + height, entity.getZ(), effect.count(), width, height, width, 0.05);
        return true;
    }
}
