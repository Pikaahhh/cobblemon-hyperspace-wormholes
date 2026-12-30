package dev.hyperspacewormholes.hyperspace;

import com.cobblemon.mod.common.api.cooking.Flavour;

// Tooltips list them in this order, and every int[] of totals has one number for each
enum DonutFlavour {
    SWEET(Flavour.SWEET, "Sweet", "meringue"),
    SPICY(Flavour.SPICY, "Spicy", "curry"),
    SOUR(Flavour.SOUR, "Sour", "jam"),
    BITTER(Flavour.BITTER, "Bitter", "chocolate"),
    DRY(Flavour.DRY, "Dry", "cream");

    final Flavour flavour;
    final String displayName;
    final String donutKind;

    DonutFlavour(Flavour flavour, String displayName, String donutKind) {
        this.flavour = flavour;
        this.displayName = displayName;
        this.donutKind = donutKind;
    }

    int getFrom(int[] totals) {
        return totals[ordinal()];
    }
}
