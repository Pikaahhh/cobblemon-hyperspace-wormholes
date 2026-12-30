package dev.hyperspacewormholes.wormholes.boss;

import com.cobblemon.mod.common.api.pokemon.PokemonProperties;
import com.cobblemon.mod.common.pokemon.Pokemon;
import com.google.common.collect.Iterables;
import dev.hyperspacewormholes.wormholes.Wormholes;
import java.util.*;
import java.util.stream.Stream;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import org.apache.commons.lang3.ObjectUtils;
import org.jetbrains.annotations.Nullable;

// Forms, variants and the boss itself can set the same things. The form wins, then the variant
final class BossForms {
    private final Boss boss;
    private final BossDef def;
    private final BossDef.Variant variant;
    private @Nullable BossCamera placedCamera;
    private int index;
    private int shownIndex;

    BossForms(Boss boss, String variant, int index) {
        this.boss = boss;
        this.def = boss.def;
        this.variant = def.getVariant(variant);
        this.index = Mth.clamp(index, -1, def.forms.size() - 1);
        this.shownIndex = this.index;
    }

    int getIndex() {
        return index;
    }

    int getShownIndex() {
        return shownIndex;
    }

    BossDef.Form getCurrent() {
        return get(index);
    }

    private BossDef.Form get(int index) {
        if (index < 0) return BossDef.Form.NONE;
        return def.forms.get(index);
    }

    String getShownName() {
        return ObjectUtils.firstNonNull(get(shownIndex).name(), variant.name(), def.name, BossBars.getNameKey(boss.entity.getPokemon()));
    }

    void placeCamera(@Nullable BossCamera camera) {
        placedCamera = camera;
    }

    @Nullable BossCamera getCamera() {
        BossCamera camera = placedCamera;
        for (int i = shownIndex; i >= 0 && camera == null; i--) camera = get(i).camera();
        return ObjectUtils.firstNonNull(camera, variant.camera(), def.camera);
    }

    @Nullable ResourceLocation getMusic() {
        return ObjectUtils.firstNonNull(getCurrent().music(), variant.music(), def.music);
    }

    @Nullable BossDef.Ultimate getUltimate() {
        return ObjectUtils.firstNonNull(getCurrent().ultimate(), def.ultimate);
    }

    List<String> getMoves() {
        return Stream.of(getCurrent().moves(), variant.moves(), def.moves).filter(moves -> !moves.isEmpty()).findFirst().orElse(List.of());
    }

    @Nullable BossDef.Form findNext() {
        boolean canSkip = boss.rules.canSkipForms();
        if (canSkip && boss.health.isLowEnoughToCatch()) return null;
        BossDef.Form lowest = null;
        for (BossDef.Form form : def.forms.subList(index + 1, def.forms.size())) {
            if (boss.hp > form.hpBelow() * boss.health.maxHp) continue;
            if (!canSkip) return form;
            lowest = form;
        }
        return lowest;
    }

    void change(BossDef.Form next) {
        index = findIndex(next);
    }

    void show(BossDef.Form next) {
        shownIndex = findIndex(next);
        List<Pokemon> allPokemon = new ArrayList<>(boss.trainers.stream().map(trainer -> trainer.bossCopy).toList());
        if (!next.properties().isBlank()) {
            PokemonProperties properties = PokemonProperties.Companion.parse(next.properties());
            properties.apply(boss.entity);
            allPokemon.forEach(properties::apply);
        }
        allPokemon.add(boss.entity.getPokemon());
        if (next.heldItem() != null) {
            ItemStack stack = new ItemStack(BuiltInRegistries.ITEM.get(next.heldItem()));
            if (stack.isEmpty()) Wormholes.LOGGER.warn("[boss] no item {} for {}'s form", next.heldItem(), boss.getNameText());
            else allPokemon.forEach(pokemon -> pokemon.swapHeldItem(stack.copy(), false, false));
        }
        boss.entity.refreshDimensions();
    }

    // indexOf would find the wrong one if two forms are written the same
    private int findIndex(BossDef.Form form) {
        return Iterables.indexOf(def.forms, other -> other == form);
    }
}
