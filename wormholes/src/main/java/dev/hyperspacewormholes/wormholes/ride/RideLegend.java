package dev.hyperspacewormholes.wormholes.ride;

/** The legend being ridden, which tints the tunnel. */
public enum RideLegend {
    NONE, SOLGALEO, LUNALA, NECROZMA;

    public static RideLegend byId(int id) {
        return id >= 0 && id < values().length ? values()[id] : NONE;
    }
}
