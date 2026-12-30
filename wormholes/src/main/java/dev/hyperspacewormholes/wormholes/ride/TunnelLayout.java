package dev.hyperspacewormholes.wormholes.ride;

import java.util.List;
import org.jetbrains.annotations.Nullable;

public record TunnelLayout(long seed, List<WarpTunnel.Wormhole> fixed, List<String> names, boolean gameColours,
                           boolean legendaries, @Nullable WormholeKind only, int onlyRings) {
    public static TunnelLayout seeded(long seed) {
        return seeded(seed, true, true, null, 0);
    }

    public static TunnelLayout seeded(long seed, boolean gameColours, boolean legendaries, @Nullable WormholeKind only, int onlyRings) {
        return new TunnelLayout(seed, List.of(), List.of(), gameColours, legendaries, only, onlyRings);
    }

    public static TunnelLayout fixed(long seed, List<WarpTunnel.Wormhole> wormholes, List<String> names) {
        return new TunnelLayout(seed, List.copyOf(wormholes), List.copyOf(names), true, true, null, 0);
    }

    public boolean isFixed() {
        return !fixed.isEmpty();
    }

    public boolean isUncharted(int index) {
        return isFixed() && index == fixed.size();
    }

    public WarpTunnel.Wormhole getWormhole(int index) {
        if (!isFixed()) {
            WarpTunnel.Wormhole base = WarpTunnel.getWormhole(seed, index, gameColours, legendaries);
            if (only == null) return base;
            return new WarpTunnel.Wormhole(index, base.distance(), base.x(), base.y(), onlyRings, only, 1f, false);
        }
        if (index < fixed.size()) return fixed.get(index);
        if (!isUncharted(index)) return new WarpTunnel.Wormhole(index, Double.POSITIVE_INFINITY, 0, 0, 0, WormholeType.BLUE);
        return new WarpTunnel.Wormhole(index, fixed.getLast().distance() + 400, 0, 0, 0, WormholeType.GREEN, 2.2f, false);
    }

    public double getWarpDistance(double moved) {
        if (isFixed()) return moved;
        return WarpTunnel.getWarpDistance(moved);
    }

    public @Nullable String getName(int index) {
        if (index >= 0 && index < names.size()) return names.get(index);
        return null;
    }

    public int firstIndexAtOrAfter(double progress) {
        if (isFixed()) return 0;
        return WarpTunnel.firstIndexAtOrAfter(progress);
    }

    public int firstWormholeAfter(double progress) {
        int i = firstIndexAtOrAfter(progress);
        while (getWormhole(i).distance() <= progress) i++;
        return i;
    }
}
