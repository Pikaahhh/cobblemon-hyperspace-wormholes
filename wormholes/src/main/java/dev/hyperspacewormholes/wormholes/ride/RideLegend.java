package dev.hyperspacewormholes.wormholes.ride;

public enum RideLegend {
    NONE, SOLGALEO, LUNALA, NECROZMA;

    public static RideLegend byId(int id) {
        if (id >= 0 && id < values().length) return values()[id];
        return NONE;
    }
}
