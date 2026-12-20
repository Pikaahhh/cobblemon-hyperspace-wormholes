package dev.hyperspacewormholes.wormholes.ride;

import dev.hyperspacewormholes.wormholes.GameplayConfig;
import dev.hyperspacewormholes.wormholes.Wormholes;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * With the game's colours, red leads to Cliff World, green to Crag World, yellow to Cave World and blue to Water
 * World. Otherwise green, orange and red are the difficulty, and gold is a legendary. Add new types at the end,
 * as they're saved and sent by ordinal.
 */
public enum WormholeType {
    BLUE(0.25f, 0.55f, 1.00f, 0, 0),
    RED(1.00f, 0.22f, 0.20f, 0, 0),
    GOLD(1.00f, 0.78f, 0.20f, 0, 12_000),
    GREEN(0.30f, 1.00f, 0.42f, 0, 0),
    WHITE(0.90f, 0.92f, 1.00f, 0, 9_000),
    PURPLE(0.72f, 0.34f, 1.00f, 21, 4_000),
    ORANGE(1.00f, 0.55f, 0.10f, 0, 0),
    YELLOW(1.00f, 0.88f, 0.18f, 0, 0),
    WATER(0.10f, 0.32f, 1.00f, 0, 0);

    private static final List<WormholeType> WILDS_COLOURS = List.of(RED, GREEN, YELLOW, WATER);
    private static final int DIFFICULTY_WEIGHT = 190;
    private static final double STAGE_EVERY = 20_000;
    private static final int MAX_STAGE = 4;

    public final float r, g, b;
    private final int weight;
    private final double minWarpDistance;

    WormholeType(float r, float g, float b, int weight, double minWarpDistance) {
        this.r = r;
        this.g = g;
        this.b = b;
        this.weight = weight;
        this.minWarpDistance = minWarpDistance;
    }

    public static WormholeType byId(int id) {
        return id >= 0 && id < values().length ? values()[id] : BLUE;
    }

    public int difficulty() {
        return switch (this) {
            case GREEN -> 1;
            case ORANGE -> 2;
            case RED -> 3;
            default -> 0;
        };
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
        for (WormholeType type : WILDS_COLOURS) {
            if (type.wildsWorld() == world) return type;
        }
        return GREEN;
    }

    public static WormholeType pick(double roll, double warpDistance, boolean gameColours, boolean legendaries) {
        GameplayConfig config = GameplayConfig.get();
        int stage = Math.min(MAX_STAGE, 1 + (int) (warpDistance / STAGE_EVERY));
        double white = warpDistance >= WHITE.minWarpDistance ? stage / 8.0 : 0;
        double gold = !gameColours && legendaries && warpDistance >= GOLD.minWarpDistance ? stage / 12.0 : 0;
        double rest = 1 - white - gold;
        double purple = rest * (warpDistance >= PURPLE.minWarpDistance ? PURPLE.weight / (double) (PURPLE.weight + DIFFICULTY_WEIGHT) : 0);
        double regular = rest - purple;
        List<WormholeType> types = new ArrayList<>(List.of(WHITE, GOLD, PURPLE));
        List<Double> chances = new ArrayList<>(List.of(white, gold, purple));
        if (gameColours) {
            for (WormholeType type : WILDS_COLOURS) {
                types.add(type);
                chances.add(regular / WILDS_COLOURS.size());
            }
        } else {
            double km = warpDistance / 1000.0;
            double red = Math.min(0.30, 0.03 + 0.03 * km);
            double orange = Math.min(0.40, 0.15 + 0.05 * km);
            types.addAll(List.of(RED, ORANGE, GREEN));
            chances.addAll(List.of(regular * red, regular * orange, regular * (1 - red - orange)));
        }
        double total = 0;
        for (int i = 0; i < types.size(); i++) {
            chances.set(i, chances.get(i) * config.colourWeight(types.get(i).colourName()));
            total += chances.get(i);
        }
        if (total <= 0) return gameColours ? WILDS_COLOURS.get(Math.min(WILDS_COLOURS.size() - 1, (int) (roll * WILDS_COLOURS.size()))) : GREEN;
        double at = roll * total;
        for (int i = 0; i < types.size(); i++) {
            if (chances.get(i) <= 0) continue;
            if (at < chances.get(i)) return types.get(i);
            at -= chances.get(i);
        }
        for (int i = types.size() - 1; i >= 0; i--) if (chances.get(i) > 0) return types.get(i);
        return GREEN;
    }

    /** As in the settings, where the game's blue is WATER. */
    public String colourName() {
        return this == WATER ? "blue" : name().toLowerCase(Locale.ROOT);
    }
}
