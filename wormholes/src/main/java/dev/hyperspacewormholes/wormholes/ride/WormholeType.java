package dev.hyperspacewormholes.wormholes.ride;

import dev.hyperspacewormholes.wormholes.*;
import java.util.*;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

public enum WormholeType implements WormholeKind {
    BLUE(0.25f, 0.55f, 1.00f),
    RED(1.00f, 0.22f, 0.20f),
    GOLD(1.00f, 0.78f, 0.20f),
    GREEN(0.30f, 1.00f, 0.42f),
    WHITE(0.90f, 0.92f, 1.00f),
    PURPLE(0.72f, 0.34f, 1.00f),
    ORANGE(1.00f, 0.55f, 0.10f),
    YELLOW(1.00f, 0.88f, 0.18f),
    WATER(0.10f, 0.32f, 1.00f);

    private static final double PURPLE_FROM = 4_000;
    private static final double WHITE_FROM = 9_000;
    private static final double GOLD_FROM = 12_000;
    private static final double PURPLE_CHANCE = 21 / 211.0;
    private static final double STAGE_LENGTH = 20_000;
    private static final int LAST_STAGE = 4;
    static final List<WormholeType> WILDS_COLOURS = List.of(RED, GREEN, YELLOW, WATER);

    public final float r, g, b;

    WormholeType(float r, float g, float b) {
        this.r = r;
        this.g = g;
        this.b = b;
    }

    @Override
    public String getId() {
        return name().toLowerCase(Locale.ROOT);
    }

    @Override
    public float[] getColour() {
        return CustomWormholes.getColour(this);
    }

    public static WormholeType byId(int id) {
        if (id >= 0 && id < values().length) return values()[id];
        return BLUE;
    }

    public String colourName() {
        if (this == WATER) return "blue";
        return getId();
    }

    public int difficulty() {
        return List.of(GREEN, ORANGE, RED).indexOf(this) + 1;
    }

    public @Nullable ResourceKey<Level> wildsWorld() {
        return switch (this) {
            case RED -> Wormholes.WILDS_CLIFF;
            case GREEN -> Wormholes.WILDS_CRAG;
            case YELLOW -> Wormholes.WILDS_CAVE;
            case WATER -> Wormholes.WILDS_WATER;
            default -> null;
        };
    }

    public static WormholeType ofWilds(ResourceKey<Level> world) {
        return WILDS_COLOURS.stream().filter(type -> type.wildsWorld() == world).findFirst().orElse(GREEN);
    }

    public static WormholeType pick(double roll, double warpDistance, boolean gameColours, boolean legendaries) {
        int stage = Math.min(LAST_STAGE, 1 + (int) (warpDistance / STAGE_LENGTH));
        double white = 0;
        if (warpDistance >= WHITE_FROM) white = stage / 8.0;
        double gold = 0;
        if (!gameColours && legendaries && warpDistance >= GOLD_FROM) gold = stage / 12.0;
        double purple = (1 - white - gold) * (warpDistance >= PURPLE_FROM ? PURPLE_CHANCE : 0);
        double regular = 1 - white - gold - purple;

        Map<WormholeType, Double> chances = new LinkedHashMap<>();
        chances.put(WHITE, white);
        chances.put(GOLD, gold);
        chances.put(PURPLE, purple);
        if (gameColours) {
            for (WormholeType type : WILDS_COLOURS) chances.put(type, regular / WILDS_COLOURS.size());
        } else {
            double km = warpDistance / 1000.0;
            double red = Math.min(0.30, 0.03 + 0.03 * km);
            double orange = Math.min(0.40, 0.15 + 0.05 * km);
            chances.put(RED, regular * red);
            chances.put(ORANGE, regular * orange);
            chances.put(GREEN, regular * (1 - red - orange));
        }

        GameplayConfig config = GameplayConfig.get();
        chances.replaceAll((type, chance) -> chance * config.getColourWeight(type.colourName()));
        if (Collections.max(chances.values()) <= 0) {
            if (gameColours) return WILDS_COLOURS.get((int) (roll * WILDS_COLOURS.size()));
            return GREEN;
        }
        return WormholePokemon.pickWeighted(List.copyOf(chances.keySet()), chances::get, () -> roll);
    }
}
