package dev.hyperspacewormholes.hyperspace;

import com.cobblemon.mod.common.api.Priority;
import com.cobblemon.mod.common.api.events.CobblemonEvents;
import com.cobblemon.mod.common.api.pokeball.catching.CaptureContext;
import com.cobblemon.mod.common.pokemon.Pokemon;
import dev.hyperspacewormholes.wormholes.GameplayConfig;
import java.util.List;
import kotlin.Unit;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;

public record DonutPowers(int humungo, int teensy, int sour, int dry) {
    public static final DonutPowers NONE = new DonutPowers(0, 0, 0, 0);

    private static final int[] HUMUNGO_MIN_SIZE = {0, 128, 160, 224};
    private static final int[] TEENSY_MAX_SIZE = {0, 127, 95, 31};
    private static final int[] EXTRA_ITEMS = {0, 2, 3, 5};
    private static final int[] EXTRA_SPAWNS = {0, 3, 6, 9};
    private static final float[] ITEM_CHANCE = {0f, 0.25f, 0.5f, 1f};
    private static final float[] CATCH_CHANCE = {0f, 0.1f, 0.2f, 0.3f};

    public static void register() {
        CobblemonEvents.POKE_BALL_CAPTURE_CALCULATED.subscribe(Priority.HIGH, event -> {
            if (event.getCaptureResult().isSuccessfulCapture()) return Unit.INSTANCE;
            if (!(event.getThrower() instanceof ServerPlayer player) || !Hyperspace.inHyperspace(player)) return Unit.INSTANCE;
            float chance = CATCH_CHANCE[WorldData.trip(player).powers.dry] * (float) GameplayConfig.get().catchingPowerMultiplier;
            if (player.getRandom().nextFloat() < chance) event.setCaptureResult(CaptureContext.Companion.successful(false));
            return Unit.INSTANCE;
        });
    }

    public static DonutPowers of(List<String> ids) {
        int[] totals = DonutBerries.getFlavours(ids);
        int sweet = DonutBoosts.getPower(totals, DonutFlavour.SWEET);
        int sour = DonutBoosts.getPower(totals, DonutFlavour.SOUR);
        int dry = DonutBoosts.getPower(totals, DonutFlavour.DRY);
        if (ids.size() >= 5) return new DonutPowers(sweet, 0, sour, dry);
        return new DonutPowers(0, sweet, sour, dry);
    }

    public void addToTooltip(List<Component> lines) {
        DonutTooltips.addPower(lines, "Humungo Power", humungo);
        DonutTooltips.addPower(lines, "Teensy Power", teensy);
        DonutTooltips.addPower(lines, "Item Power", sour);
        DonutTooltips.addPower(lines, "Big Haul", sour);
        DonutTooltips.addPower(lines, "Encounter Power", dry);
        DonutTooltips.addPower(lines, "Catching Power", dry);
    }

    public void applySize(Pokemon pokemon, RandomSource random) {
        if (humungo + teensy == 0) return;
        GameplayConfig config = GameplayConfig.get();
        int roll;
        double multiplier;
        if (humungo > 0) {
            roll = random.nextIntBetweenInclusive(HUMUNGO_MIN_SIZE[humungo], 255);
            multiplier = config.humungoPowerMultiplier;
        } else {
            roll = random.nextIntBetweenInclusive(0, TEENSY_MAX_SIZE[teensy]);
            multiplier = config.teensyPowerMultiplier;
        }
        float scale = 0.5f + roll / 255f;
        pokemon.setScaleModifier(Math.max(0.1f, 1 + (scale - 1) * (float) multiplier));
    }

    public float getItemChance() {
        return Math.min(1f, ITEM_CHANCE[sour] * (float) GameplayConfig.get().itemPowerMultiplier);
    }

    public int getExtraItems() {
        return (int) Math.round(EXTRA_ITEMS[sour] * GameplayConfig.get().bigHaulPowerMultiplier);
    }

    public int getMaxNearby(int base) {
        return base + (int) Math.round(EXTRA_SPAWNS[dry] * GameplayConfig.get().encounterPowerMultiplier);
    }
}
