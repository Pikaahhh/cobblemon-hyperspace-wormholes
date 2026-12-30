package dev.hyperspacewormholes.wormholes.ride;

import com.cobblemon.mod.common.api.pokemon.PokemonProperties;
import com.cobblemon.mod.common.api.pokemon.feature.StringSpeciesFeature;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import dev.hyperspacewormholes.wormholes.Wormholes;
import dev.hyperspacewormholes.wormholes.boss.*;
import java.util.Objects;

// Ultra Necrozma has to be plain Necrozma again before anyone can catch it. Mega Showdown's effect does that if it
// works, if not the fusion gets taken off directly
final class NecrozmaDefeat {
    private final PokemonEntity boss;
    private boolean poweredDown;

    NecrozmaDefeat(PokemonEntity boss) {
        this.boss = boss;
    }

    void tick(BossDef def, int tick) {
        // The scene starts on tick 1, so an effect at 0 plays then
        int effectAt = Math.max(1, Math.min(def.defeatEffect.at(), def.defeatTicks));
        if (tick == effectAt) poweredDown = playPowerDownEffect(def.defeatEffect);
        if (poweredDown) boss.setNoAi(true);
        if (tick != Math.min(def.defeatFormTicks, def.defeatTicks)) return;
        Bosses.release(boss);
        makeCatchable(def);
    }

    private boolean playPowerDownEffect(BossDef.DefeatEffect effect) {
        if (effect.id().isEmpty()) return false;
        try {
            BossFormScene.playEffect(boss.getPokemon(), effect.id(), effect.aspects(), false);
            return true;
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            Wormholes.LOGGER.warn("[necrozma] couldn't start the power-down effect {}, so its form is set directly",
                    effect.id(), e);
            return false;
        }
    }

    private void makeCatchable(BossDef def) {
        String properties = Objects.requireNonNullElse(def.defeatedProperties, "");
        if (poweredDown) properties = properties.replaceAll("(^|\\s)prism_fusion=\\S*", " ").trim();
        else unfuse();
        PokemonProperties.Companion.parse(properties + " uncatchable=false").apply(boss);
        boss.getPokemon().removeHeldItem();
        boss.getPokemon().heal();
        boss.setBattleId(null);
        boss.refreshDimensions();
    }

    void finish() {
        if (!isFused()) return;
        Wormholes.LOGGER.warn("[necrozma] Necrozma didn't take its own form back by the end of its defeat scene (aspects {}), "
                + "so it is set", boss.getPokemon().getAspects());
        unfuse();
        boss.refreshDimensions();
    }

    private void unfuse() {
        new StringSpeciesFeature("prism_fusion", "none").apply(boss);
    }

    private boolean isFused() {
        return boss.getPokemon().getAspects().stream()
                .anyMatch(aspect -> aspect.endsWith("-fusion") && !aspect.equals("none-fusion"));
    }
}
